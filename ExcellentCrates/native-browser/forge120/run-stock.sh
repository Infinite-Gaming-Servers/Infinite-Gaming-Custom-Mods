#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
source vendor-cp.sh
test "${OUTSIDE_NET_NS:?outer network namespace}" != "$(readlink /proc/self/ns/net)"
python3 loopback.py
sha256sum -c --status proofs/MODULE-SHA256.txt
d=$(mktemp -d "$PWD/build/stock.XXXXXXXX")
trap 'rm -rf -- "$d"' EXIT
mkdir "$d/mods"; ln -s "$libs" "$d/libraries"
cp build/candidate-a.jar "$d/mods/igs-crates-forge120-readonly-candidate.jar"
printf 'eula=false\n' >"$d/eula.txt"
printf 'server-ip=127.0.0.1\nserver-port=0\nonline-mode=true\n' >"$d/server.properties"
(
 cd "$d"
 timeout 85 "$j17/bin/java" -Xmx660m -XX:ActiveProcessorCount=3 -Dforge.logging.console.level=debug -Dlog4j2.disableJmx=true \
      @libraries/net/minecraftforge/forge/1.20.1-47.4.23/unix_args.txt nogui
)>proofs/local-stock.log 2>&1 || { tail -70 proofs/local-stock.log;exit 1; }
grep -Eiq 'Found (valid )?mod file .*igs-crates-forge120-readonly-candidate\.jar' proofs/local-stock.log "$d/logs/debug.log"
grep -Eiq 'Found .*snakeyaml-engine|snakeyaml-engine.*(dependency|jarinjar|locator)' proofs/local-stock.log "$d/logs/debug.log"
grep -Fiq 'need to agree to the EULA' proofs/local-stock.log
grep -qx eula=false "$d/eula.txt"
python3 ../../verification/crates_boundaries.py stock proofs/local-stock.log
cmp build/candidate-a.jar "$d/mods/igs-crates-forge120-readonly-candidate.jar"
printf '%s\n' 'PASS S01 official Forge 47.4.23 Java17 stock discovery identifies one exact SRG read-only mod and unchanged nested YAML Engine' \
 'PASS S02 stock eula=false remains intact and blocks world/gameplay; no authentication, player save or activation run' |tee proofs/stock.txt
