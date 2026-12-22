#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Offline parity check. Arguments: pinned mcMMO experience.yml (or - for stdin), Minecraft 1.21.1 client JAR."""
import hashlib, json, pathlib, re, sys, zipfile

if len(sys.argv) != 3:
    raise SystemExit(__doc__)
upstream = sys.stdin.buffer.read() if sys.argv[1] == "-" else pathlib.Path(sys.argv[1]).read_bytes()
if hashlib.sha256(upstream).hexdigest() != "15049dadefe3a4d2deaa6b811585f6353dcc32d3f4141ff550762463bf0bc170":
    raise SystemExit("Wrong upstream mcMMO experience.yml (expected commit 2b99a73)")
mining = upstream.decode().split("    Mining:\n")[-1]
mining = re.split(r"^    \S", mining, maxsplit=1, flags=re.M)[0]
payouts = {k.lower(): int(v) for k, v in re.findall(r"^        (\w+): (\d+)\s*$", mining, re.M)}
src = (pathlib.Path(__file__).resolve().parents[3]/"Common/1.21.1/src/main/java/igs/skillwork/GatheringCatalog.java").read_text()
decl = src.split("enum Ore {",1)[1].split(";",1)[0]
rows = {k.lower(): (int(x), item, int(lo or 1), int(hi or 1)) for k,x,item,lo,hi in
        re.findall(r'([A-Z_]+)\((\d+),"([a-z_]+)"(?:,(\d+),(\d+))?\)',decl)}
def require(ok, why):
    if not ok: raise SystemExit(why)
with zipfile.ZipFile(sys.argv[2]) as client:
    require(json.loads(client.read("version.json"))["id"]=="1.21.1","Wrong Minecraft version")
    root="data/minecraft/loot_table/blocks/"
    natural_ids = {n[len(root):-5] for n in client.namelist() if n.startswith(root) and n.endswith("_ore.json")} | {"ancient_debris"}
    require(set(rows)==natural_ids,"Java ore set differs from all stock ore IDs plus ancient debris")
    for name,(xp,item,lo,hi) in rows.items():
        require(payouts.get(name)==xp,"Upstream XP mismatch: "+name)
        pools=json.loads(client.read(root+name+".json"))["pools"]
        require(len(pools)==1 and pools[0]["rolls"]==1 and len(pools[0]["entries"])==1,"Unknown loot pools: "+name)
        entry=pools[0]["entries"][0]
        if entry["type"]=="minecraft:alternatives":
            branches=entry["children"]
            require(len(branches)==2 and branches[0]["name"]=="minecraft:"+name and
                    "minecraft:silk_touch" in json.dumps(branches[0].get("conditions")),"Unknown loot alternatives: "+name)
            entry=branches[1]
        require(entry["type"]=="minecraft:item" and entry["name"]=="minecraft:"+item and not entry.get("conditions"),"Wrong native item: "+name)
        range_seen=(1,1)
        for f in entry.get("functions",[]):
            if f["function"]=="minecraft:set_count":
                require(not f.get("add",False) and f["count"]["type"]=="minecraft:uniform","Unknown count model: "+name)
                range_seen=(f["count"]["min"],f["count"]["max"])
            elif f["function"]=="minecraft:apply_bonus":
                require(f["enchantment"]=="minecraft:fortune","Unknown unenchanted tool modifier: "+name)
            else:
                require(f["function"]=="minecraft:explosion_decay","Unknown native loot modifier: "+name)
        require(range_seen==(lo,hi),"Wrong native count range: "+name)
        print(f"PASS ore data {name}: {xp} Mining XP, {lo}..{hi} {item}")
