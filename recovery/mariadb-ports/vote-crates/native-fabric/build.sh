#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?JDK 21 path required}"
: "${FABRIC_FIXTURE_INPUT:?Stopped disposable Fabric Loader 0.19.5 & Fabric API 0.116.18+1.21.1 test directory}"
runtime=$(realpath "$FABRIC_FIXTURE_INPUT")
original="$runtime/server.jar"
intermediary="$runtime/.fabric/remappedJars/minecraft-1.21.1-0.19.5/server-intermediary.jar"
check() { printf '%s  %s\n' "$1" "$2" | sha256sum -c --status -; }
check e3bc55693e93cda0188f2e60aea28113fc647c5e85a15fa3d1b347349231b4bb "$original"
check 93044e4dd46de5d8136701292f05e868da096d2c9fddb4793e4fdbcc63efc695 "$runtime/libs/fabric-loader-0.19.5.jar"
check 1cb46442dda6d3be9979a2619610eb1c1f6641cd7ed7cb3eec058589ce9eed46 "$runtime/mods/fabric-api.jar"
check 0e63909bd8f6b5c79c9e64900b4227e4921bc2a17af669f249c9b13f6ac7a2f6 "$intermediary"
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/client" native-fabric/build
mod_cp=""
for id in api-base lifecycle-events-v1 networking-api-v1 command-api-v2; do
  matches=("$runtime"/.fabric/processedMods/fabric-"$id"-*.jar)
  [[ ${#matches[@]} == 1 && -f ${matches[0]} ]]
  mod_cp="$mod_cp:${matches[0]}"
done
cp="$intermediary$mod_cp:$runtime/libs/fabric-loader-0.19.5.jar:$runtime/libraries/com/mojang/authlib/6.0.54/authlib-6.0.54.jar:$runtime/libraries/com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar"
"$JAVA_HOME/bin/javac" --release 21 -proc:none -Xlint:all -Werror -d "$tmp/client" gateway/src/dev/igs/recovery/bridge/BackendClient.java
"$JAVA_HOME/bin/javac" --release 21 -proc:none -Xlint:all -Werror -cp "$tmp/client:$cp" -d "$tmp/classes" native-fabric/src/dev/igs/recovery/fabric/FabricVoteClaims.java
"$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z --file native-fabric/build/igs-vote-claims-fabric-1.21.1-staging.jar \
  -C "$tmp/classes" . -C "$tmp/client" . -C native-fabric/resources fabric.mod.json
sha256sum native-fabric/build/igs-vote-claims-fabric-1.21.1-staging.jar
