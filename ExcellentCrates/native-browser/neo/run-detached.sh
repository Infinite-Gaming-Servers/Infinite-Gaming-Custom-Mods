#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
native=$PWD
source neo-cp.sh
test "${OUTSIDE_NET_NS:?outer network namespace}" != "$(readlink /proc/self/ns/net)"
python3 loopback.py
sha256sum -c --status proofs/MODULE-SHA256.txt
p=$(mktemp -d "$PWD/build/detached.XXXXXXXX")
trap 'rm -rf -- "$p"' EXIT
mkdir "$p/policy"
"${J}/bin/java" -cp build/neo-candidate-a.jar:build/classes-test dev.igs.crates.policy.ContractProof >proofs/kernel.txt
"${J}/bin/java" -cp build/neo-candidate-a.jar:build/classes-test dev.igs.crates.policy.ProtectedSaveContractProof >proofs/dependency.txt
"${J}/bin/java" -cp build/neo-candidate-a.jar:build/classes-test dev.igs.crates.admission.PolicyProof "$p/policy" >proofs/policy.txt
official="$NEO/libraries/net/neoforged/neoforge/21.1.250/unix_args.txt"
(
 cd "$p"
 "${J}/bin/java" -Xmx680m -XX:ActiveProcessorCount=3 -Dlog4j2.disableJmx=true \
 -cp "$native/build/classes-test:$native/build/neo-candidate-a.jar:$CP" dev.igs.crates.preview.DetachedBrowserProof "$p" "$official"
) > proofs/local-detached-raw.log 2>&1 || { tail -100 proofs/local-detached-raw.log;exit 1; }
grep -E 'PASS [NGE] ' proofs/local-detached-raw.log|sed -E 's/.*(PASS [NGE] )/\1/'|sed -E 's/\x1b\[[0-9;]*m//g' > proofs/detached.txt
test "$(grep -c '^PASS E ' proofs/detached.txt)" = 6
test "$(grep -c '^PASS G ' proofs/detached.txt)" = 13
test "$(grep -c '^PASS N ' proofs/detached.txt)" -ge 22
cat proofs/detached.txt
