#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Offline detached and binary verification on the official 43.5.2 install. Does not launch a server.
set -euo pipefail
cd "$(dirname "$0")"
root="$PWD"
bash build-native.sh
l=$(realpath "${FORGE_LIBRARIES:?}"); j17=$(realpath "${JAVA17_HOME:?}");j21=$(realpath "${JAVA21_HOME:?}")
cache=$(realpath "${SKILLWORK_MAPPING_CACHE:-build/sdk}")
fver=1.19.2-43.5.2; mver=1.19.2-20220805.130853
f="$l/net/minecraftforge/forge/$fver"; mc="$l/net/minecraft/server/$mver"
mod="$root/build/skillwork-forge.jar";u="$f/forge-$fver-universal.jar";p="$f/forge-$fver-server.jar";v="$mc/server-$mver-srg.jar"
asm="$l/org/ow2/asm/asm/9.7.1/asm-9.7.1.jar:$l/org/ow2/asm/asm-tree/9.7.1/asm-tree-9.7.1.jar"
a=$(mktemp -d "$root/build/test.XXXXXXXX");trap 'rm -rf "$a"' EXIT
mkdir -p "$a/abi" "$a/test"
"$j21/bin/javac" --release 17 -proc:none -cp "$asm" -d "$a/abi" tools/OriginHooks119.java
"$j17/bin/java" -cp "$a/abi:$asm" OriginHooks119 "$mod" "$p" "$v" "$u"
IFS=: read -ra entries <<< "$(sed -n 's/^-DlegacyClassPath=//p' "$f/unix_args.txt")"
deps=(); for e in "${entries[@]}";do deps+=("$l/${e#libraries/}");done
named="$cache/forge-named.jar:$cache/vanilla-named.jar:$u$(printf ':%s' "${deps[@]}")"
"$j21/bin/javac" --release 17 -proc:none -cp "$mod:$named" -d "$a/test" src/test/java/igs/skillwork/legacy119/SiteCases.java
"$j21/bin/jar" --create --date=2024-01-01T00:00:00Z --file "$a/test-named.jar" -C "$a/test" .
art="$l/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
"$j17/bin/java" -Xmx400m -XX:ActiveProcessorCount=2 -jar "$art" --input "$a/test-named.jar" --output "$a/test-srg.jar" --names "$cache/to-srg.tsrg" --lib "$cache/vanilla-named.jar" --lib "$cache/forge-named.jar" --lib "$mod" --threads 2 > "$a/remap.log" 2>&1
cd "$a"
"$j17/bin/java" -Xmx500m -XX:ActiveProcessorCount=2 -cp "$a/test-srg.jar:$mod:$v:$mc/server-$mver-extra.jar:$u$(printf ':%s' "${deps[@]}")" igs.skillwork.legacy119.SiteCases
