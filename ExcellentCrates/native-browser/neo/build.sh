#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
lp=$(realpath "${LUCKPERMS_API_JAR:?LuckPerms API 5.4 compile-only jar}")
printf '%s  %s\n' 086e3971ea63c0b5ad567881b2dfd955acbbffa24fe85ceac8abf54b114ce986 "$lp" | sha256sum -c --status -
source neo-cp.sh
printf '%s  %s\n' 1808fab692dc44b2d474295d1cdd9f1fe8a7dceab4f594210873646fafdf1359 "$NEOSRV" \
 1f9cc68fe9ec0416475d34ce76e95a696b9721d5d338168563dab0632c3d2956 "$API" \
 26ca9c40d7e1681190b428583c38816852218e78df3f8bdb60a59a78503aec71 "$VAN" \
 c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37 "$YAML" |sha256sum -c --status -
sha256sum -c --status SOURCE-INPUTS.sha256
mkdir -p build/{a,b,classes-test,package/META-INF/jarjar} proofs
# Prevent removed/renamed classes leaking from an earlier invocation.
find build/a build/b build/classes-test -type f -name '*.class' -delete
cp "$YAML" build/package/META-INF/jarjar/snakeyaml-engine-2.10.jar
cp resources/META-INF/jarjar/metadata.json build/package/META-INF/jarjar/
cp resources/META-INF/neoforge.mods.toml build/package/META-INF/
mapfile -t list < <(find src ../shared/src -name '*.java'|LC_ALL=C sort)
opts=(--release 21 -proc:none -Xlint:all,-classfile -Werror)
for d in a b;do
 "$J/bin/javac" "${opts[@]}" -cp "$CP:$lp" -d "build/$d" "${list[@]}"
 "$J/bin/jar" --create --date=2024-01-01T00:00:00Z --file "build/neo-candidate-$d.jar" -C "build/$d" dev -C build/package META-INF -C . COPYING
done
cmp build/{neo-candidate-a,neo-candidate-b}.jar
sha256sum build/neo-candidate-a.jar |tee proofs/MODULE-SHA256.txt
if [[ "${MODULE_MODE:-full}" != source-build-only ]];then
 mapfile -t qa < <(find tests ../shared/tests -name '*.java'|LC_ALL=C sort)
 "$J/bin/javac" "${opts[@]}" -cp "build/neo-candidate-a.jar:$CP" -d build/classes-test "${qa[@]}"
 python3 audit-package.py build/neo-candidate-a.jar >proofs/package.txt
 printf '%s\n' 'PASS L reproducible exact NeoForge production-candidate class and resource bytes (two clean compiles), without packaged tests' >proofs/build.txt
fi
