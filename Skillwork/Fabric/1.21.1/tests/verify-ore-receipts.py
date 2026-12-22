#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Pair every observed natural site with its own durable award, not only a sorted XP distribution."""
import hashlib, pathlib, re, sys, uuid
if len(sys.argv) != 2:
    raise SystemExit("Pass the disposable game fixture's coordinate file and SQL rows on stdin")
p=pathlib.Path(__file__).resolve().parents[3]/"Common/1.21.1/src/main/java/igs/skillwork/GatheringCatalog.java"
body=p.read_text().split("enum Ore {",1)[1].split(";",1)[0]
xp={name.lower():int(n) for name,n in re.findall(r"([A-Z_]+)\((\d+),",body)}
observed={}
for line in pathlib.Path(sys.argv[1]).read_text().splitlines():
    name, packed = line.split()
    if name == "reserve": continue
    if name in observed or name not in xp: raise SystemExit("Unexpected fixture site: "+name)
    dim="minecraft:the_nether" if name=="ancient_debris" or name.startswith("nether_") else "minecraft:overworld"
    tag=f"skillwork:block:v1:{dim}:{int(packed)}".encode()
    receipt=uuid.UUID(bytes=hashlib.md5(tag,usedforsecurity=False).digest(),version=3).hex.upper()
    observed[name]=(receipt, uuid.UUID(int=221).hex.upper(), "1", str(xp[name]))
if len(observed)!=19 or len(xp)!=19: raise SystemExit("Expected all nineteen stock ores")
actual=[tuple(row.rstrip().split("\t")) for row in sys.stdin]
if len(actual)!=len(observed) or set(actual)!=set(observed.values()): raise SystemExit("Receipt, owner, ore payout or skill did not match the actual mined coordinate")
print("PASS FABRIC-ORE-SQL exact per-coordinate owner, Mining skill and XP for all 19 native deposits")
