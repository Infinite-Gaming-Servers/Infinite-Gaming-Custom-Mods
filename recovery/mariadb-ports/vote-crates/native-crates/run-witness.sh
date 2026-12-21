#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?JDK 21 path required}"
: "${FABRIC_FIXTURE_INPUT:?Verified stopped Fabric 1.21.1 test runtime}"
runtime=$(realpath "$FABRIC_FIXTURE_INPUT")
mc="$runtime/.fabric/remappedJars/minecraft-1.21.1-0.19.5/server-intermediary.jar"
check() { printf '%s  %s\n' "$1" "$2" | sha256sum -c --status -; }
check e3bc55693e93cda0188f2e60aea28113fc647c5e85a15fa3d1b347349231b4bb "$runtime/server.jar"
check 93044e4dd46de5d8136701292f05e868da096d2c9fddb4793e4fdbcc63efc695 "$runtime/libs/fabric-loader-0.19.5.jar"
check 1cb46442dda6d3be9979a2619610eb1c1f6641cd7ed7cb3eec058589ce9eed46 "$runtime/mods/fabric-api.jar"
check 8d7efad10a5ed4c5eec43f134f9e441f0d09ca6c442ee67f16ee18b054a5f6b4 "$runtime/mods/fabric-gametest.jar"
check 0e63909bd8f6b5c79c9e64900b4227e4921bc2a17af669f249c9b13f6ac7a2f6 "$mc"
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
mkdir "$tmp"/{apps,guard,mods,proof}
cp="$mc:$runtime/libs/fabric-loader-0.19.5.jar:$runtime/mods/fabric-gametest.jar:$runtime/libraries/com/mojang/authlib/6.0.54/authlib-6.0.54.jar"
"$JAVA_HOME/bin/javac" --release 21 -proc:none -Xlint:all -Werror -cp "$cp" -d "$tmp/apps" \
  native-crates/src/dev/igs/recovery/crates/CanonicalAwardWitness.java native-crates/test/dev/igs/recovery/crates/WitnessGameTest.java
"$JAVA_HOME/bin/javac" --release 21 -proc:none -Xlint:all -Werror -d "$tmp/guard" native-fabric/guard/LocalOnlyGuard.java
printf '%s\n' 'Premain-Class: LocalOnlyGuard' > "$tmp/guard.mf"
"$JAVA_HOME/bin/jar" --create --file "$tmp/guard.jar" --manifest "$tmp/guard.mf" -C "$tmp/guard" .
"$JAVA_HOME/bin/jar" --create --file "$tmp/mods/qa-crates-witness.jar" \
  -C "$tmp/apps" . -C native-crates/test-resources fabric.mod.json
cp "$runtime/server.jar" "$tmp/"
cp "$runtime/mods/"{fabric-api,fabric-gametest}.jar "$tmp/mods/"
ln -s "$runtime/libs" "$tmp/libs"
echo eula=false > "$tmp/eula.txt"
(
 cd "$tmp"
 "$JAVA_HOME/bin/java" -Xmx2g -Dlog4j2.disableJmx=true -Djava.security.manager=allow -javaagent:guard.jar \
  -Dfabric-api.gametest -Dfabric-api.gametest.report-file=proof/result.xml -Dfabric.gameJarPath=server.jar \
  -cp 'libs/*' net.fabricmc.loader.impl.launch.knot.KnotServer nogui > proof/console.log 2>&1
) || { tail -80 "$tmp/proof/console.log"; exit 1; }
sed -nE 's/^.*\[STDOUT\]: (PASS W[0-9]+ .*)$/\1/p' "$tmp/proof/console.log"
grep -q 'All 1 required tests passed' "$tmp/proof/console.log"
grep 'witnessgametest' "$tmp/proof/result.xml"
