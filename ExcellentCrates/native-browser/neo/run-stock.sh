#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
source neo-cp.sh
test "${OUTSIDE_NET_NS:?outer network namespace}" != "$(readlink /proc/self/ns/net)"
python3 loopback.py
sha256sum -c --status proofs/MODULE-SHA256.txt
r=$(mktemp -d "$PWD/build/stock.XXXXXXXX")
trap 'rm -rf -- "$r"' EXIT
run(){
 local sub="$1";local d="$r/$sub";mkdir -p "$d/mods"
 ln -s "$NEO/libraries" "$d/libraries"
 cp build/neo-candidate-a.jar "$d/mods/igs-crates-neo-readonly-candidate.jar"
 if [[ "$sub" == double-owner ]];then
   local old="${LEGACY_PREVIEW:?checked independent predecessor artifact}"
   printf '%s  %s\n' 2357e6db989a1a6ac2d0969464a5a19da00611bf3889d8240660fb3803b11195 "$old"|sha256sum -c --status -
   cp "$old" "$d/mods/previous-readonly-preview.jar"
 fi
 printf 'eula=false\n' >"$d/eula.txt"
 printf 'server-ip=127.0.0.1\nserver-port=0\nonline-mode=true\n' >"$d/server.properties"
 local result=0
 (
  cd "$d"
  timeout 95 "$J/bin/java" -Xmx660m -XX:ActiveProcessorCount=3 -Djava.net.preferIPv4Stack=true -Dlog4j2.disableJmx=true \
      @libraries/net/neoforged/neoforge/21.1.250/unix_args.txt nogui
 ) >"$r/$sub.log" 2>&1 || result=$?
 cp "$r/$sub.log" "proofs/local-stock-$sub.log"
 if [[ -f "$d/logs/debug.log" ]];then cp "$d/logs/debug.log" "proofs/local-stock-$sub-debug.log";fi
 grep -qx eula=false "$d/eula.txt"
 cmp build/neo-candidate-a.jar "$d/mods/igs-crates-neo-readonly-candidate.jar"
 python3 ../../verification/crates_boundaries.py stock "$r/$sub.log"
 test "$result" -ne 124
 if [[ "$sub" == single-owner ]];then
    if [[ "$result" != 0 ]];then tail -60 "$r/$sub.log";return 1;fi
    grep -Eiq 'Found (valid )?mod file .*igs-crates-neo-readonly-candidate\.jar' "$r/$sub.log" "$d/logs/debug.log"
    grep -Eiq 'Found .*snakeyaml-engine|snakeyaml-engine.*(dependency|jarinjar|locator)' "$r/$sub.log" "$d/logs/debug.log"
    grep -Fiq 'need to agree to the EULA' "$r/$sub.log"
    printf '%s\n' 'PASS S01 official exact NeoForge discovered one genuine read-only mod and pinned unchanged nested YAML Engine' \
     'PASS S02 eula=false remained untouched and official stock launcher halted before constructor or world/gameplay' >proofs/stock.txt
 else
    grep -Eiq 'incompatible|loading errors' "$r/$sub.log"
    grep -Fqi 'igs_excellentcrates_preview' "$r/$sub.log"
    grep -Fqi 'igs_crates' "$r/$sub.log"
    printf '%s\n' 'PASS S03 actual official loader withheld old split preview alongside new single owner, eula=false and no world' >>proofs/stock.txt
 fi
}
run single-owner
run double-owner
cat proofs/stock.txt
