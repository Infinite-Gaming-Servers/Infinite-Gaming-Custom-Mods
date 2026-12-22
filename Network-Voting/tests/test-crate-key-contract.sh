#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Four independent JVMs: each runs the real catalogue parser from one user-supplied Crates build.
set -euo pipefail
umask 077
[[ $# == 4 ]] || { echo "Usage: $0 <Forge-1.19.2.jar> <Forge-1.20.1.jar> <NeoForge-1.21.1.jar> <Fabric-1.21.1.jar>" >&2; exit 2; }
: "${JAVA_HOME:?JDK 21 required}"
home=$(cd "$(dirname "$0")/.." && pwd)
gateway="$home/gateway/work/gateway/build/gateway.jar"
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
"$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -cp "$gateway" -d "$tmp" "$home/tests/CrateKeyContractCheck.java"
targets=(forge119 forge120 neo fabric)
for i in 0 1 2 3; do
    jar=$1; shift
    nested=META-INF/jarjar/snakeyaml-engine-2.10.jar
    if [[ ${targets[$i]} == fabric ]]; then nested=META-INF/jars/snakeyaml-engine-2.10.jar; fi
    python3 - "$jar" "$nested" "$tmp/yaml.jar" "${targets[$i]}" <<'PY'
import json,pathlib,sys,tomllib,zipfile
jar,nested,out,target=sys.argv[1:]
with zipfile.ZipFile(jar) as z:
    if target=="fabric":
        meta=json.loads(z.read("fabric.mod.json"))
        ok=meta["id"]=="igs_crates" and meta["environment"]=="server" and all(
            meta["depends"].get(k) in (v,"="+v) for k,v in
            [("minecraft","1.21.1"),("fabricloader","0.19.5"),("fabric-api","0.116.18+1.21.1")])
    else:
        meta=tomllib.loads(z.read("META-INF/"+("neoforge.mods.toml" if target=="neo" else "mods.toml")).decode())
        pins={"forge119":{"minecraft":"1.19.2","forge":"43.5.2"},
              "forge120":{"minecraft":"1.20.1","forge":"47.4.23"},
              "neo":{"minecraft":"1.21.1","neoforge":"21.1.250"}}[target]
        deps={d["modId"]:d["versionRange"] for d in meta["dependencies"]["igs_crates"]}
        ok=any(m["modId"]=="igs_crates" for m in meta["mods"]) and all(deps.get(k)=="["+v+"]" for k,v in pins.items())
    if not ok: raise SystemExit("Crates loader/target mismatch: "+target)
    pathlib.Path(out).write_bytes(z.read(nested))
PY
    echo "Crates catalogue: ${targets[$i]}"
    "$JAVA_HOME/bin/java" -cp "$gateway:$tmp:$jar:$tmp/yaml.jar" CrateKeyContractCheck
done
