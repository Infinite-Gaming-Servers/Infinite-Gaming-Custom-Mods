#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
: "${JAVA_HOME:?JDK 21}"
source classpath.sh
(cd "$NROOT";sha256sum -c --strict --status "$OLDPWD/NEO-INPUTS.sha256")
mkdir -p build proofs
x=$(mktemp -d /tmp/igs-neo-direct-vote-build.XXXXXXXXX)
trap 'rm -rf -- "$x"' EXIT
javac=("$JAVA_HOME/bin/javac" --release 21 -proc:none -Xlint:all,-classfile -Werror)
jar=("$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z)
mapfile -t sources < <(find src -type f -name '*.java' | LC_ALL=C sort)
for i in a b; do
 mkdir "$x/$i"
 "${javac[@]}" -cp "$NX" -d "$x/$i" "${sources[@]}"
 "${jar[@]}" --file "build/candidate-$i.jar" -C "$x/$i" dev -C resources META-INF/neoforge.mods.toml
done
cmp build/candidate-a.jar build/candidate-b.jar
mkdir "$x/test"
"${javac[@]}" -cp "build/candidate-a.jar:$NX" -d "$x/test" test/dev/igs/recovery/neo/*.java
"$JAVA_HOME/bin/java" -cp "build/candidate-a.jar:$x/test" dev.igs.recovery.neo.ModelProof | tee proofs/model.log
"$JAVA_HOME/bin/java" -Dlog4j2.disableJmx=true -cp "build/candidate-a.jar:$x/test:$NX" dev.igs.recovery.neo.NativeAbsence | tee proofs/absence.log
sha256sum build/candidate-a.jar | tee proofs/EXACT-CANDIDATE.txt
