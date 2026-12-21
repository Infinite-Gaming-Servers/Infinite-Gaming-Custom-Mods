#!/usr/bin/env python3
"""Verify the loader preview package, not runtime behavior."""
import hashlib
import io
import sys
from zipfile import ZipFile
import json

jar = sys.argv[1]
with ZipFile(jar) as file:
    paths = file.namelist()
    assert file.testzip() is None
    assert len(set(paths)) == len(paths)
    assert not any("NativeProof" in p or "NativeSqlProof" in p or "proofmixin" in p or p.startswith("data/skillwork/structure/") or p.startswith("data/minecraft/loot_table/") for p in paths)
    assert not any(p.endswith((".key", ".p12", ".sqlite")) for p in paths)
    assert "LICENSE" in paths and "THIRD_PARTY_NOTICES.md" in paths
    assert "igs/skillwork/SkillworkNeo.class" in paths
    assert "igs/skillwork/XpStore.class" in paths
    assert "igs/skillwork/AwardWorker.class" in paths
    assert "igs/skillwork/MiningRules.class" not in paths
    assert "igs/skillwork/GatheringCatalog.class" in paths
    assert "igs/skillwork/mixin/FishingHookMixin.class" in paths
    assert "skillwork.mixins.json" in paths
    assert 'modId="skillwork"' in file.read("META-INF/neoforge.mods.toml").decode()
    metadata = json.loads(file.read("META-INF/jarjar/metadata.json"))
    jars = metadata["jars"]
    assert len(jars) == 1
    jdbc = file.read(jars[0]["path"])
    assert hashlib.sha256(jdbc).hexdigest() == "42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4"
    with ZipFile(io.BytesIO(jdbc)) as vendor:
        assert vendor.testzip() is None
        assert "org/mariadb/jdbc/Driver.class" in vendor.namelist()
    assert "licenses/MariaDB-Connector-J-LGPL-2.1.txt" in paths
    assert b"LESSER GENERAL PUBLIC LICENSE" in file.read("licenses/MariaDB-Connector-J-LGPL-2.1.txt")
    assert "org/mariadb/jdbc/Driver.class" not in paths
print("PASS preview package structure, fixture exclusion, exact JDBC nest and notices")
