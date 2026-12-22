#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
: "${FABRIC_SDK:?Pinned official Fabric SDK}" "${JAVA_HOME:?JDK 21}"
sdk=$(realpath "$FABRIC_SDK")
(cd "$sdk"; sha256sum -c --strict --status "$OLDPWD/FABRIC-INPUTS.sha256")
mkdir -p build proofs
mapfile -t deps < <(find "$sdk/libraries" "$sdk/compile-fabric" -type f -name '*.jar' | LC_ALL=C sort)
cp="$sdk/server-intermediary.jar:$sdk/lifecycle.jar:$sdk/launcher-libs/fabric-loader.jar$(printf ':%s' "${deps[@]}")"
javac=("$JAVA_HOME/bin/javac" --release 21 -proc:none -Xlint:all,-classfile -Werror)
jar=("$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z)
mapfile -t sources < <(find src -type f -name '*.java' | LC_ALL=C sort)
x=$(mktemp -d /tmp/igs-voting-fabric-build.XXXXXXXXX)
trap 'rm -rf -- "$x"' EXIT
for i in a b; do
  mkdir "$x/$i"
  "${javac[@]}" -cp "$cp" -d "$x/$i" "${sources[@]}"
  "${jar[@]}" --file "build/candidate-$i.jar" -C "$x/$i" dev -C resources fabric.mod.json
done
cmp build/candidate-a.jar build/candidate-b.jar
mkdir "$x/game" "$x/pure"
if [[ -f test/dev/igs/recovery/fabric/NativeProof.java ]]; then
  "${javac[@]}" -cp "build/candidate-a.jar:$cp:$sdk/mods/fabric-gametest.jar" -d "$x/game" test/dev/igs/recovery/fabric/NativeProof.java
  "${jar[@]}" --file build/native-proof.jar -C "$x/game" dev -C gamespec fabric.mod.json
fi
if [[ -f test/dev/igs/recovery/fabric/ModelProof.java ]]; then
  "${javac[@]}" -cp build/candidate-a.jar -d "$x/pure" test/dev/igs/recovery/fabric/ModelProof.java
  "$JAVA_HOME/bin/java" -cp "build/candidate-a.jar:$x/pure" dev.igs.recovery.fabric.ModelProof | tee proofs/model.log
fi
sha256sum build/candidate-a.jar | tee proofs/EXACT-CANDIDATE.txt
