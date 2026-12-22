#!/usr/bin/env bash
set -euo pipefail
: "${NEO_SDK:?Pinned official NeoForge dedicated installation}"
NROOT=$(realpath "$NEO_SDK")
NAPI="$NROOT/libraries/net/neoforged/neoforge/21.1.250"
PATCHED="$NAPI/neoforge-21.1.250-server.jar"
UNIVERSAL="$NAPI/neoforge-21.1.250-universal.jar"
MINE="$NROOT/libraries/net/minecraft/server/1.21.1-20240808.144430"
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$NAPI/unix_args.txt")
IFS=: read -ra files <<<"$legacy"
NX="$PATCHED:$UNIVERSAL:$MINE/server-1.21.1-20240808.144430-srg.jar:$MINE/server-1.21.1-20240808.144430-extra.jar"
for f in "${files[@]}"; do [[ -f "$NROOT/$f" ]]; NX="$NX:$NROOT/$f"; done
