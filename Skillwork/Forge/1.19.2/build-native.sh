#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Offline developer build, Linux/Bash. Requires the Forge installer's official 43.5.2 server libraries.
set -euo pipefail
cd "$(dirname "$0")"
root="$PWD"

lib=$(realpath "${FORGE_LIBRARIES:?Official installed Forge 1.19.2-43.5.2 libraries directory}")
jdk17=$(realpath "${JAVA17_HOME:?Java 17 used by the official remapper}")
jdk21=$(realpath "${JAVA21_HOME:?Compiler with --release 17}")
driver=$(realpath "${MARIADB_CONNECTOR_JAR:?Original MariaDB Connector/J 3.5.11 jar}")
version=1.19.2-43.5.2; maps=1.19.2-20220805.130853
f="$lib/net/minecraftforge/forge/$version"; mc="$lib/net/minecraft/server/$maps"
patched="$f/forge-$version-server.jar"; uni="$f/forge-$version-universal.jar"
vanilla="$mc/server-$maps-srg.jar"; extra="$mc/server-$maps-extra.jar"
official="$mc/server-$maps-mappings.txt"
merged="$lib/de/oceanlabs/mcp/mcp_config/$maps/mcp_config-$maps-mappings-merged.txt"
art="$lib/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
srg="$lib/net/minecraftforge/srgutils/0.5.6/srgutils-0.5.6.jar"
sum(){ test "$(sha256sum "$2" | cut -d' ' -f1)" = "$1" || { printf 'Unexpected input: %s\n' "$2" >&2; exit 2; }; }
sum 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$driver"
sum 18c6084b06a112d1480dfd6c37d5ed92c9f8feaba3d8159719e0197813fef97a "$vanilla"
sum 6b9bd8f6e6b7e5871d7e35d1d0516a15a76347c2399523826d63551a5d809db2 "$patched"
sum c3c92daf8669bf2329af90da3d79f909976e90c728e1a896131ad273cf4b7077 "$uni"
sum c459a06a0ff995c31335100c84fb018f12b392bb0574b5cf9e448b10f7cb3679 "$art"
sum 1aaf0178677961242c52e101c1ba8e1ee96dad054295e20eb15b98f4e6fe2e3d "$srg"
sum e3e93dac4d886924ff3b81ce5d210925b9e4112776fdef4d0e6d5fefb062a879 "$official"
sum 0f118fa240b8e17d7f7756a8d4faad3d8f547133ac115e2d730db770b65df684 "$merged"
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
sum 7ecf16ef27e231822e17fa5b31bf9608819140a7f04d700ba327e9e29634ae82 "$cache/to-srg.tsrg"
sum cff31fefa3bab21b56d8f3a6f64f7fcdebff5e3ddf7d49057461a619be0b3bcc "$cache/to-named.tsrg"
if [[ ! -f "$cache/forge-named.jar" ]];then
    "${remap[@]}" --input "$patched" --output "$cache/forge-named.jar" --names "$cache/to-named.tsrg" --lib "$vanilla" --threads 2
fi
if [[ ! -f "$cache/vanilla-named.jar" ]];then
    "${remap[@]}" --input "$vanilla" --output "$cache/vanilla-named.jar" --names "$cache/to-named.tsrg" --lib "$patched" --threads 2
fi
sum a9ebbacb134ce67006158a9747724656952d7abd6362aaaec22c399ae1d674e7 "$cache/forge-named.jar"
sum 1131e76bdfaa15e5c21f5f3735fb88256a6650d255e1386d560efaebd4f06f0f "$cache/vanilla-named.jar"
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$f/unix_args.txt"); test -n "$legacy"
IFS=: read -ra entries <<< "$legacy"; deps=()
for entry in "${entries[@]}";do
    [[ "$entry" == libraries/* && "$entry" != *..* && -f "$lib/${entry#libraries/}" ]]
    deps+=("$lib/${entry#libraries/}")
done
deps+=("$lib/net/minecraftforge/javafmllanguage/$version/javafmllanguage-$version.jar")
cp="$cache/forge-named.jar:$cache/vanilla-named.jar:$extra:$uni$(printf ':%s' "${deps[@]}")"
mapfile -t sources < <(find src/main/java -name '*.java' | LC_ALL=C sort)
"$jdk21/bin/javac" --release 17 -proc:none -cp "$cp" -d "$work/classes" "${sources[@]}"
cp -r src/main/resources/. "$work/resources/"
cp "$driver" "$work/resources/META-INF/jarjar/mariadb-java-client-3.5.11.jar"
cp LICENSE NOTICE.md "$work/resources/";cp -r licenses "$work/resources/"
printf 'Manifest-Version: 1.0\nMixinConfigs: skillwork119.mixins.json\n\n' > "$work/manifest"
"$jdk21/bin/jar" --create --date=2024-01-01T00:00:00Z --file "$work/named.jar" --manifest "$work/manifest" -C "$work/classes" . -C "$work/resources" .
libs=(--lib "$cache/forge-named.jar" --lib "$cache/vanilla-named.jar" --lib "$uni")
for dep in "${deps[@]}";do libs+=(--lib "$dep");done
"${remap[@]}" --input "$work/named.jar" --output "$work/skillwork-forge.jar" --names "$cache/to-srg.tsrg" --threads 2 "${libs[@]}" >build/reobf.log 2>&1
mv "$work/skillwork-forge.jar" build/skillwork-forge.jar
sha256sum build/skillwork-forge.jar
