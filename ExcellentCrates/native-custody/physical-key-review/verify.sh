#!/usr/bin/env bash
# Detached native registry and copied-source survey; no commands, game login, database, issuer, or item writes.
set -euo pipefail
umask 077
cd "$(dirname "$0")";root=$PWD
case "${1:-}" in forge119|forge120|neo) target=$1;;*) echo 'expected forge119, forge120 or neo' >&2;exit 2;;esac
test "${OUTSIDE_NET_NS:?outside net namespace}" != "$(readlink /proc/self/ns/net)"
python3 ../forge119-mixed/loopback.py
sha256sum -c --status SOURCE-INPUTS.sha256
browser=$(realpath "../../native-browser/$target")
tmp=$(mktemp -d);trap 'rm -rf -- "$tmp"' EXIT
mkdir "$tmp/api" "$tmp/qa"
if [[ "$target" == neo ]];then
 source "$browser/neo-cp.sh";compiler="$J/bin";runtime="$compiler/java";mod="$browser/build/neo-candidate-a.jar";abi="$mod:$CP";stock="$abi";release=21
else
 source "$browser/vendor-cp.sh"
 if [[ "$target" == forge119 ]];then yaml=$(realpath "${F119_YAML:?pinned YAML Engine}");else yaml=$(realpath "${F120_YAML:?pinned YAML Engine}");fi
 printf '%s  %s\n' c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37 "$yaml"|sha256sum --check --status -
 compiler="$j21/bin";runtime="$j17/bin/java";release=17;mod="$browser/build/candidate-a.jar"
 abi="$browser/build/named.jar:$named1:$named2:$extra:$universal:$yaml$cp";stock="$mod:$vanilla:$extra:$universal:$yaml$cp"
fi
(cd "$browser";sha256sum -c --status proofs/MODULE-SHA256.txt)
"$compiler/javac" --release "$release" -proc:none -Xlint:all,-classfile -Werror -cp "$abi" -d "$tmp/api" src/dev/igs/crates/keyreview/SourceKeyReview.java "loader/$target/dev/igs/crates/keyreview/RegistryView.java"
"$compiler/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/review-named.jar" -C "$tmp/api" dev -C ../offer-planner COPYING
"$compiler/javac" --release "$release" -proc:none -Xlint:all,-classfile -Werror -cp "$tmp/review-named.jar:$abi" -d "$tmp/qa" tests/common/dev/igs/crates/keyreview/KeyCases.java "tests/$target/dev/igs/crates/keyreview/NativeCheck.java"
"$compiler/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/tests-named.jar" -C "$tmp/qa" dev
if [[ "$target" == neo ]];then review="$tmp/review-named.jar";qa="$tmp/tests-named.jar";else
 args=(--names "$mapping" --threads 2 --lib "$browser/build/named.jar" --lib "$named1" --lib "$named2" --lib "$universal" --lib "$yaml")
 IFS=: read -ra items <<<"${cp#:}";for file in "${items[@]}";do args+=(--lib "$file");done
 review="$tmp/review.jar";qa="$tmp/tests.jar"
 "$runtime" -Xmx550m -XX:ActiveProcessorCount=2 -jar "$fart" --input "$tmp/review-named.jar" --output "$review" "${args[@]}" >"$tmp/remap-review.log" 2>&1
 "$runtime" -Xmx550m -XX:ActiveProcessorCount=2 -jar "$fart" --input "$tmp/tests-named.jar" --output "$qa" --lib "$tmp/review-named.jar" "${args[@]}" >"$tmp/remap-tests.log" 2>&1
fi
echo "SURVEY-SHA256 $(sha256sum "$review"|cut -d' ' -f1)"
(cd "$tmp";"$runtime" -Xmx520m -XX:ActiveProcessorCount=2 -Dlog4j2.disableJmx=true -cp "$qa:$review:$stock" dev.igs.crates.keyreview.NativeCheck "$tmp/input") >"$tmp/report" 2>&1 || { grep -E 'PASS KY|Exception|Error|at dev\.igs' "$tmp/report"|tail -20;exit 1; }
grep -Eo 'PASS KY[0-9]+ .+' "$tmp/report" |sed -E 's/\x1b\[[0-9;]*m//g;s/[[:space:]]+$//' |tee "$tmp/results"
test "$(grep -c '^PASS KY' "$tmp/results")" -eq 16
