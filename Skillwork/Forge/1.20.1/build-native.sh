#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Offline developer build, Linux/Bash. Requires the Forge installer's official 47.4.23 server libraries.
set -euo pipefail
cd "$(dirname "$0")"
root="$PWD"
shared="$(cd ../../Common/1.21.1/src/main/java/igs/skillwork && pwd)"
lib=$(realpath "${FORGE_LIBRARIES:?Official installed Forge 1.20.1-47.4.23 libraries directory}")
jdk17=$(realpath "${JAVA17_HOME:?Java 17 used by the official remapper}")
jdk21=$(realpath "${JAVA21_HOME:?Compiler with --release 17}")
driver=$(realpath "${MARIADB_CONNECTOR_JAR:?Original MariaDB Connector/J 3.5.11 jar}")
version=1.20.1-47.4.23; maps=1.20.1-20230612.114412
f="$lib/net/minecraftforge/forge/$version"; mc="$lib/net/minecraft/server/$maps"
patched="$f/forge-$version-server.jar"; uni="$f/forge-$version-universal.jar"
vanilla="$mc/server-$maps-srg.jar"; extra="$mc/server-$maps-extra.jar"
official="$mc/server-$maps-mappings.txt"
merged="$lib/de/oceanlabs/mcp/mcp_config/$maps/mcp_config-$maps-mappings-merged.txt"
art="$lib/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
srg="$lib/net/minecraftforge/srgutils/0.5.6/srgutils-0.5.6.jar"
sum(){ test "$(sha256sum "$2" | cut -d' ' -f1)" = "$1" || { printf 'Unexpected input: %s\n' "$2" >&2; exit 2; }; }
sum 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$driver"
sum 16c690f52a92ef272f3e3a5a841cbb24dadff19da5a895885b9520c5a108be38 "$extra"
sum cba463381db0c98d6da71ab879c8eee4e66146cb1af5449cf1525f159f56bba2 "$vanilla"
sum 8936b063f89dbb10d1411769de1df72c130328072198f4863dde0a6b5ce218ca "$patched"
sum 98a6c0a2318c1788db6f592357eb00d09b15316f054942ba432f71027f074fef "$uni"
sum c459a06a0ff995c31335100c84fb018f12b392bb0574b5cf9e448b10f7cb3679 "$art"
sum 1aaf0178677961242c52e101c1ba8e1ee96dad054295e20eb15b98f4e6fe2e3d "$srg"
sum dca153d20defb32cfac3f069c3bf77b3e13c30ae63847637479d3137e099bb72 "$official"
sum ea4366a7c3ddf9e1857a3edb1d81887d44efd7c5c0c3d1e321fc85feead857f4 "$merged"
cache="${SKILLWORK_MAPPING_CACHE:-$root/build/sdk}"
mkdir -p build "$cache"
cache=$(realpath "$cache")
work=$(mktemp -d "$root/build/compile.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{classes,maps,resources/META-INF/jarjar}
remap=("$jdk17/bin/java" -Xmx560m -XX:ActiveProcessorCount=2 -jar "$art")
if [[ ! -f "$cache/to-named.tsrg" || ! -f "$cache/to-srg.tsrg" ]];then
    "$jdk21/bin/javac" --release 17 -proc:none -cp "$srg" -d "$work/maps" tools/JoinMappings.java
    "$jdk17/bin/java" -cp "$work/maps:$srg" JoinMappings "$official" "$merged" "$cache"
fi
sum 0f1a879883cebeccc992580733958ffdc2796ef611d69cf12f1d8cddbb1a7e84 "$cache/to-srg.tsrg"
sum 01266147e3bdaf6a26d739e4f3ad9177d60bc09c6e65205133710463eb32f5e1 "$cache/to-named.tsrg"
if [[ ! -f "$cache/forge-named.jar" ]];then
    "${remap[@]}" --input "$patched" --output "$cache/forge-named.jar" --names "$cache/to-named.tsrg" --lib "$vanilla" --threads 2
fi
if [[ ! -f "$cache/vanilla-named.jar" ]];then
    "${remap[@]}" --input "$vanilla" --output "$cache/vanilla-named.jar" --names "$cache/to-named.tsrg" --lib "$patched" --threads 2
fi
sum b1084565390f4629dbbbc185adedafe3b065fb34eba85814010ec9ec007b73dd "$cache/forge-named.jar"
sum 5d6dbfd931fe1e0b1e3c0d2bb1363bc0e050d0e557808300f9b836be4c202603 "$cache/vanilla-named.jar"
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$f/unix_args.txt"); test -n "$legacy"
IFS=: read -ra entries <<< "$legacy"; deps=()
for entry in "${entries[@]}";do
    [[ "$entry" == libraries/* && "$entry" != *..* && -f "$lib/${entry#libraries/}" ]]
    deps+=("$lib/${entry#libraries/}")
done
deps+=("$lib/net/minecraftforge/javafmllanguage/$version/javafmllanguage-$version.jar")
cp="$cache/forge-named.jar:$cache/vanilla-named.jar:$extra:$uni$(printf ':%s' "${deps[@]}")"
mapfile -t sources < <(find src/main/java -name '*.java' | LC_ALL=C sort)
"$jdk21/bin/javac" --release 17 -proc:none -cp "$cp" -d "$work/classes" "${sources[@]}" "$shared/GatheringCatalog.java"
cp -r src/main/resources/. "$work/resources/"
cp "$driver" "$work/resources/META-INF/jarjar/mariadb-java-client-3.5.11.jar"
cp LICENSE NOTICE.md "$work/resources/";cp -r licenses "$work/resources/"
printf 'Manifest-Version: 1.0\nMixinConfigs: skillwork-forge.mixins.json\n\n' > "$work/manifest"
"$jdk21/bin/jar" --create --date=2024-01-01T00:00:00Z --file "$work/named.jar" --manifest "$work/manifest" -C "$work/classes" . -C "$work/resources" .
libs=(--lib "$cache/forge-named.jar" --lib "$cache/vanilla-named.jar" --lib "$uni")
for dep in "${deps[@]}";do libs+=(--lib "$dep");done
"${remap[@]}" --input "$work/named.jar" --output "$work/skillwork-forge.jar" --names "$cache/to-srg.tsrg" --threads 2 "${libs[@]}" >build/reobf.log 2>&1
mv "$work/skillwork-forge.jar" build/skillwork-forge.jar
sha256sum build/skillwork-forge.jar
if [[ "${1:-}" == --verify-ores ]];then
    mkdir "$work/tests" "$work/abi"
    "$jdk21/bin/javac" --release 17 -proc:none -cp "$work/classes:$cp" -d "$work/tests" src/test/java/igs/skillwork/ForgeOreChecks.java
    "$jdk21/bin/jar" --create --date=2024-01-01T00:00:00Z --file "$work/test-named.jar" -C "$work/tests" .
    "${remap[@]}" --input "$work/test-named.jar" --output "$work/test-srg.jar" --names "$cache/to-srg.tsrg" --lib "$work/named.jar" --threads 2 "${libs[@]}" >build/test-reobf.log 2>&1
    # Detached stock registry/data only (no world/server or Mixin application).
    "$jdk17/bin/java" -XX:ActiveProcessorCount=2 -Xmx480m -cp "$work/test-srg.jar:build/skillwork-forge.jar:$vanilla:$extra:$uni$(printf ':%s' "${deps[@]}")" igs.skillwork.ForgeOreChecks
    asm=$(find "$lib/org/ow2/asm/asm" "$lib/org/ow2/asm/asm-tree" -name '*.jar'|paste -sd :)
    "$jdk21/bin/javac" --release 17 -proc:none -cp "$asm" -d "$work/abi" tools/CheckHooks.java
    "$jdk17/bin/java" -cp "$work/abi:$asm" CheckHooks build/skillwork-forge.jar "$patched" "$vanilla" "$uni"
fi
