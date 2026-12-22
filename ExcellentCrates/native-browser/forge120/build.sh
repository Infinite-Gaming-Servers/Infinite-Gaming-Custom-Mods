#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
lp=$(realpath "${LUCKPERMS_API_JAR:?LuckPerms API 5.4 compile-only jar}")
printf '%s  %s\n' 086e3971ea63c0b5ad567881b2dfd955acbbffa24fe85ceac8abf54b114ce986 "$lp" | sha256sum -c --status -
source vendor-cp.sh
yaml=$(realpath "${F120_YAML:?exact unmodified YAML Engine}")
printf '%s  %s\n' 8936b063f89dbb10d1411769de1df72c130328072198f4863dde0a6b5ce218ca "$patched" \
cba463381db0c98d6da71ab879c8eee4e66146cb1af5449cf1525f159f56bba2 "$vanilla" \
98a6c0a2318c1788db6f592357eb00d09b15316f054942ba432f71027f074fef "$universal" \
16c690f52a92ef272f3e3a5a841cbb24dadff19da5a895885b9520c5a108be38 "$extra" \
c459a06a0ff995c31335100c84fb018f12b392bb0574b5cf9e448b10f7cb3679 "$fart" \
b1084565390f4629dbbbc185adedafe3b065fb34eba85814010ec9ec007b73dd "$named1" \
5d6dbfd931fe1e0b1e3c0d2bb1363bc0e050d0e557808300f9b836be4c202603 "$named2" \
0f1a879883cebeccc992580733958ffdc2796ef611d69cf12f1d8cddbb1a7e84 "$mapping" \
c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37 "$yaml" |sha256sum -c --status -
sha256sum -c --status SOURCE-INPUTS.sha256
mkdir -p build/{classes,tests,package/META-INF/jarjar} proofs
# Prevent removed/renamed classes leaking from an earlier invocation.
find build/classes build/tests -type f -name '*.class' -delete
cp "$yaml" build/package/META-INF/jarjar/snakeyaml-engine-2.10.jar
cp resources/META-INF/{mods.toml,jarjar/metadata.json} build/package/META-INF/
mv build/package/META-INF/metadata.json build/package/META-INF/jarjar/
entry="$named1:$named2:$extra:$universal:$yaml$cp"
opts=(--release 17 -proc:none -Xlint:all,-classfile -Werror)
mapfile -t entries < <(find src ../shared/src -name '*.java'|LC_ALL=C sort)
"${j21}/bin/javac" "${opts[@]}" -cp "$entry:$lp" -d build/classes "${entries[@]}"
"${j21}/bin/jar" --create --date=2024-01-01T00:00:00Z --file build/named.jar -C build/classes dev -C build/package META-INF -C . COPYING
args=(--names "$mapping" --threads 2 --lib "$named1" --lib "$named2" --lib "$universal" --lib "$yaml")
IFS=: read -ra deps <<<"${cp#:}"
for n in "${deps[@]}";do args+=(--lib "$n");done
remap=("$j17/bin/java" -Xmx700m -XX:ActiveProcessorCount=2 -jar "$fart")
for d in a b;do "${remap[@]}" --input build/named.jar --output "build/candidate-$d.jar" "${args[@]}" >"proofs/local-reobf-$d.log" 2>&1;done
cmp build/{candidate-a,candidate-b}.jar
sha256sum build/candidate-a.jar|tee proofs/MODULE-SHA256.txt
"${j21}/bin/javap" -p -v -cp build/candidate-a.jar dev.igs.crates.preview.PreviewMenu >proofs/local-legacy-reobf-abi.log 
grep -q 'major version: 61' proofs/local-legacy-reobf-abi.log 
grep -Eq 'net/minecraft/world/item/ItemStack\.m_[0-9]+_' proofs/local-legacy-reobf-abi.log
if [[ "${MODULE_MODE:-full}" != source-build-only ]];then
 mapfile -t qa < <(find tests ../shared/tests -name '*.java'|LC_ALL=C sort)
 "${j21}/bin/javac" "${opts[@]}" -cp "build/named.jar:$entry" -d build/tests "${qa[@]}"
 "${j21}/bin/jar" --create --date=2024-01-01T00:00:00Z --file build/named-tests.jar -C build/tests dev
 "${remap[@]}" --input build/named-tests.jar --output build/detached-tests.jar --lib build/named.jar "${args[@]}" >proofs/local-reobf-tests.log 2>&1
 python3 audit-package.py build/candidate-a.jar >proofs/package.txt
 printf '%s\n' 'PASS P official ForgeAutoRenamingTool on vendor Java17, real Java17 bytecode and deterministic exact SRG module repeated byte-for-byte' >proofs/build.txt
fi
