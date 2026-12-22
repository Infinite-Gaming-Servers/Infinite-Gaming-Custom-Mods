#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
source forge-classpath.sh
sha256sum -c --strict --status IMMUTABLE-COMMON.sha256
(cd "$FHOME";sha256sum -c --strict --status "$OLDPWD/FORGE120-INPUTS.sha256")
"$JDK17/bin/java" --version | head -1 | grep -E '^openjdk 17\.'
mkdir -p build/view proofs
x=$(mktemp -d /tmp/igs-forge120-voting-build.XXXXXXXX)
trap 'rm -rf -- "$x"' EXIT
javac=("$JAVA_HOME/bin/javac" --release 17 -proc:none -Xlint:all,-classfile -Werror)
jar=("$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z)
"$JAVA_HOME/bin/javac" --release 17 -cp "$SRGU" -d "$x" BuildOfficialMaps.java
"$JDK17/bin/java" -cp "$x:$SRGU" BuildOfficialMaps "$MOJ" "$MCP" build/view/named-to-srg.tsrg build/view/srg-to-named.tsrg
remap(){
  local original=$1 output=$2 mapping=$3;shift 3
  "$JDK17/bin/java" -Xmx620m -jar "$FART" --input "$original" --output "$output" --names "$mapping" --threads 2 "$@"
}
helper=(--lib "$X" --lib "$U")
for lib in "${DEPS[@]}";do helper+=(--lib "$lib");done
remap "$P" build/view/forge-named.jar build/view/srg-to-named.tsrg --lib "$V" "${helper[@]}" >"$x/patched-map.log" 2>&1
remap "$V" build/view/vanilla-named.jar build/view/srg-to-named.tsrg --lib "$P" "${helper[@]}" >"$x/vanilla-map.log" 2>&1
dev="build/view/forge-named.jar:build/view/vanilla-named.jar:$EXTRA"
mapfile -t sources < <(find src -type f -name '*.java' | LC_ALL=C sort)
libs=(--lib build/view/forge-named.jar --lib build/view/vanilla-named.jar "${helper[@]}")
for k in a b;do
  mkdir -p "$x/$k"
  "${javac[@]}" -cp "$dev" -d "$x/$k" "${sources[@]}"
  "${jar[@]}" --file "$x/named-$k.jar" -C "$x/$k" dev -C resources META-INF/mods.toml
  remap "$x/named-$k.jar" "build/candidate-$k.jar" build/view/named-to-srg.tsrg "${libs[@]}" >"$x/reobf-$k.log" 2>&1
done
cmp build/candidate-a.jar build/candidate-b.jar
cp "$x/named-a.jar" build/named.jar
mkdir "$x/test"
"${javac[@]}" -cp "build/named.jar:$dev" -d "$x/test" test/dev/igs/recovery/*.java
"${jar[@]}" --file "$x/test-named.jar" -C "$x/test" dev
remap "$x/test-named.jar" build/test-srg.jar build/view/named-to-srg.tsrg --lib build/named.jar "${libs[@]}" >"$x/test-reobf.log" 2>&1
python3 ../../verification/crates_boundaries.py archive forge120-item build/candidate-a.jar --javap "$JAVA_HOME/bin/javap"
sha256sum build/candidate-a.jar build/test-srg.jar | tee proofs/EXACT-BUILD.txt
