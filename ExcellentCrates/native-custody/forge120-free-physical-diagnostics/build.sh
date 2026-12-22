#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
source vendor-cp.sh
mkdir -p build/{classes,tests,package/META-INF/jarjar} logs
cp resources/META-INF/mods.toml build/package/META-INF/
cp resources/META-INF/jarjar/metadata.json build/package/META-INF/jarjar/
cp "$yaml" build/package/META-INF/jarjar/snakeyaml-engine-2.10.jar
mapfile -t entries < <(find src -name '*.java'|LC_ALL=C sort)
entry="$named1:$named2:$extra:$universal:$yaml$cp"
opts=(--release 17 -proc:none -Xlint:all,-classfile -Werror)
"$j21/bin/javac" "${opts[@]}" -cp "$entry" -d build/classes "${entries[@]}"
mapfile -t qa < <(find tests -name '*.java'|LC_ALL=C sort)
"$j21/bin/javac" "${opts[@]}" -cp "build/classes:$entry:$driver" -d build/tests "${qa[@]}"
(
 cd build/classes; find dev -type f -name '*.class'|LC_ALL=C sort >../entries
 "$j21/bin/jar" --create --date=2024-01-01T00:00:00Z --file ../named.jar @../entries -C ../package META-INF
 cd ../tests; find dev -type f -name '*.class'|LC_ALL=C sort >../testslist
 "$j21/bin/jar" --create --date=2024-01-01T00:00:00Z --file ../named-tests.jar @../testslist
)
args=(--names "$mapping" --threads 2 --lib "$named1" --lib "$named2" --lib "$universal" --lib "$yaml")
IFS=: read -ra extras <<<"${cp#:}"
for n in "${extras[@]}";do args+=(--lib "$n");done
remap=("$j17/bin/java" -Xmx700m -XX:ActiveProcessorCount=2 -jar "$fart")
for k in a b;do "${remap[@]}" --input build/named.jar --output "build/witness-$k.jar" "${args[@]}" >"logs/reobf-$k.log" 2>&1;done
"${remap[@]}" --input build/named-tests.jar --output build/witness-test.jar --lib build/named.jar "${args[@]}" >logs/reobf-tests.log 2>&1
cmp build/witness-a.jar build/witness-b.jar
"$j21/bin/jar" tf build/witness-a.jar >logs/JAR-ENTRIES.txt
python3 ../../verification/crates_boundaries.py archive forge120-free-physical-diagnostics build/witness-a.jar --javap "$j21/bin/javap"
"$j21/bin/javap" -v -p -cp build/witness-a.jar dev.igs.crates.forgewitness.LegacySavedWitness >logs/reobf-abi.txt
grep -q 'major version: 61' logs/reobf-abi.txt
grep -Eq 'net/minecraft/world/item/ItemStack\.m_[0-9]+_' logs/reobf-abi.txt
sha256sum build/witness-a.jar build/witness-test.jar |tee logs/EXACT.txt
