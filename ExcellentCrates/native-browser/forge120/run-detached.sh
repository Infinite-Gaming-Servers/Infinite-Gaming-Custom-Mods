#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
native=$PWD
source vendor-cp.sh
test "${OUTSIDE_NET_NS:?outer network namespace}" != "$(readlink /proc/self/ns/net)"
python3 loopback.py
sha256sum -c --status proofs/MODULE-SHA256.txt
p=$(mktemp -d "$PWD/build/detached.XXXXXXXX")
trap 'rm -rf -- "$p"' EXIT
mkdir "$p/policy"
j="$j17/bin/java"
test "$("$j" -version 2>&1|head -1|grep -c '"17\.')" = 1
base="$native/build/candidate-a.jar:$native/build/detached-tests.jar"
"$j" -cp "$base" dev.igs.crates.policy.ContractProof >proofs/kernel.txt
"$j" -cp "$base" dev.igs.crates.policy.ProtectedSaveContractProof >proofs/dependency.txt
"$j" -cp "$base" dev.igs.crates.admission.PolicyProof "$p/policy" >proofs/policy.txt
(
 cd "$p"
 "$j" -Xmx680m -XX:ActiveProcessorCount=3 -Dlog4j2.disableJmx=true \
  -cp "$base:$vanilla:$extra:$universal:$F120_YAML$cp" dev.igs.crates.preview.DetachedBrowserProof "$p" "$f/unix_args.txt"
) >proofs/local-detached-raw.log 2>&1 || { tail -75 proofs/local-detached-raw.log;exit 1; }
grep -E 'PASS [NGE] ' proofs/local-detached-raw.log|sed -E 's/.*(PASS [NGE] )/\1/'|sed -E 's/\x1b\[[0-9;]*m//g' >proofs/detached.txt
test "$(grep -c '^PASS E ' proofs/detached.txt)" = 6
test "$(grep -c '^PASS G ' proofs/detached.txt)" = 14
test "$(grep -c '^PASS N ' proofs/detached.txt)" -ge 24
cat proofs/detached.txt
