#!/usr/bin/env python3
"""Crosscheck the selected Java values with experience.yml from the pinned upstream source."""
import re
import sys
from pathlib import Path

config = Path(sys.argv[1]).read_text()
java = Path("src/main/java/igs/skillwork/GatheringCatalog.java").read_text()
blocks = java.split("    static int fish(", 1)[0]
fish = java.split("    static int fish(", 1)[1].split("    static long eligible(", 1)[0]
section = config.split("\nExperience_Values:\n", 1)[1]
payouts = {}
ability = None
for line in section.splitlines():
    if line and not line[0].isspace() and not line.startswith("#"):
        break
    name = re.fullmatch(r"    ([A-Za-z_]+):", line)
    if name:
        ability = name.group(1).lower()
        payouts[ability] = {}
    value = re.fullmatch(r"        ([A-Za-z_]+): (\d+)", line)
    if value and ability:
        payouts[ability][value.group(1).lower()] = int(value.group(2))
lookup = {"mining":"mining", "wood":"woodcutting", "dig":"excavation", "plant":"herbalism"}
hits = []
for keys, fn, value in re.findall(r"case\s+((?:\s*[\"\w:,])+?)\s*->\s*(mining|wood|dig|plant)\((\d+)\);", blocks):
    for key in re.findall(r'"minecraft:([a-z_]+)"', keys):
        assert payouts[lookup[fn]].get(key) == int(value), (fn, key, value)
        hits.append((lookup[fn], key))
for key, value in re.findall(r'case "minecraft:([a-z_]+)" -> ([\d_]+);', fish):
    assert payouts["fishing"].get(key) == int(value), (key, value)
    hits.append(("fishing", key))
assert len(hits) == len(set(hits)) and len(hits) >= 80, len(hits)
print(f"PASS all {len(hits)} supported resource base payouts match pinned mcMMO")
