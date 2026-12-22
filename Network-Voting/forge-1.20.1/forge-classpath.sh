#!/usr/bin/env bash
set -euo pipefail
: "${FORGE120_HOME:?Official Forge 1.20.1/47.4.23 dedicated install}" "${JDK17:?Pinned Java17}" "${JAVA_HOME:?JDK21 for compiler}"
FHOME=$(realpath "$FORGE120_HOME")
LIB="$FHOME/libraries"
VER=1.20.1-47.4.23
STOCK=1.20.1-20230612.114412
F="$LIB/net/minecraftforge/forge/$VER"
M="$LIB/net/minecraft/server/$STOCK"
P="$F/forge-$VER-server.jar";U="$F/forge-$VER-universal.jar"
V="$M/server-$STOCK-srg.jar";X="$M/server-$STOCK-extra.jar"
MOJ="$M/server-$STOCK-mappings.txt"
MCP="$LIB/de/oceanlabs/mcp/mcp_config/$STOCK/mcp_config-$STOCK-mappings-merged.txt"
FART="$LIB/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
SRGU="$LIB/net/minecraftforge/srgutils/0.5.6/srgutils-0.5.6.jar"
check_inputs(){
    for x in "$P" "$U" "$V" "$X" "$MOJ" "$MCP" "$FART" "$SRGU" "$F/unix_args.txt"; do
       [[ -s "$x" ]] || { echo "Pinned input unavailable: ${x##*/}" >&2;return 2; }
    done
}
check_inputs
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$F/unix_args.txt")
[[ -n "$legacy" ]]
IFS=: read -ra pieces <<<"$legacy"
DEPS=()
for f in "${pieces[@]}";do
  [[ "$f" == libraries/* && "$f" != *..* && -s "$FHOME/$f" ]]
  DEPS+=("$FHOME/$f")
done
DEPS+=("$LIB/net/minecraftforge/javafmllanguage/$VER/javafmllanguage-$VER.jar")
DEPS+=("$LIB/net/minecraftforge/fmlcore/$VER/fmlcore-$VER.jar")
EXTRA="$X:$U$(printf ':%s' "${DEPS[@]}")"
