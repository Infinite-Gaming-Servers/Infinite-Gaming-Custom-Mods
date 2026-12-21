#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?JDK 21 path required}"
: "${FABRIC_FIXTURE_INPUT:?Verified stopped Fabric GameTest fixture directory}"
runtime=$(realpath "$FABRIC_FIXTURE_INPUT")
printf '%s  %s\n' 8d7efad10a5ed4c5eec43f134f9e441f0d09ca6c442ee67f16ee18b054a5f6b4 "$runtime/mods/fabric-gametest.jar" | sha256sum -c --status -
bash native-fabric/build.sh
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp"/{test,guard}
mc="$runtime/.fabric/remappedJars/minecraft-1.21.1-0.19.5/server-intermediary.jar"
cp="$mc:$runtime/libs/fabric-loader-0.19.5.jar:$runtime/libraries/com/mojang/authlib/6.0.54/authlib-6.0.54.jar:$runtime/libraries/com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar:$runtime/mods/fabric-gametest.jar"
for id in api-base lifecycle-events-v1 networking-api-v1 command-api-v2; do
  matches=("$runtime"/.fabric/processedMods/fabric-"$id"-*.jar)
  [[ ${#matches[@]} == 1 && -f ${matches[0]} ]]
  cp="$cp:${matches[0]}"
done
"$JAVA_HOME/bin/javac" --release 21 -proc:none -Xlint:all -Werror \
  -cp "native-fabric/build/igs-vote-claims-fabric-1.21.1-staging.jar:gateway/build/gateway.jar:$cp" \
  -d "$tmp/test" native-fabric/test/dev/igs/recovery/fabric/*.java bridge/tests/dev/igs/recovery/BridgeChecks.java tests/dev/igs/recovery/LiveChecks.java
"$JAVA_HOME/bin/javac" --release 21 -Xlint:all -Werror -d "$tmp/guard" native-fabric/guard/LocalOnlyGuard.java
printf '%s\n' 'Premain-Class: LocalOnlyGuard' > "$tmp/guard.mf"
"$JAVA_HOME/bin/jar" --create --file native-fabric/build/guard.jar --manifest "$tmp/guard.mf" -C "$tmp/guard" .
"$JAVA_HOME/bin/jar" --create --file native-fabric/build/qa-award.jar -C "$tmp/test" . -C native-fabric/award-test-resources fabric.mod.json
"$JAVA_HOME/bin/jar" --create --file native-fabric/build/qa-fabric.jar -C "$tmp/test" . -C native-fabric/test-resources fabric.mod.json
