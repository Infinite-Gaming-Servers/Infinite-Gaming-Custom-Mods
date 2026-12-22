#!/usr/bin/env bash
set -euo pipefail
NEO=$(realpath "${IGS_PREVIEW_NEO:?exact NeoForge 21.1.250 installed server}")
J=$(realpath "${IGS_PREVIEW_JDK:?exact Java 21 JDK}")
F="$NEO/libraries/net/neoforged/neoforge/21.1.250"
M="$NEO/libraries/net/minecraft/server/1.21.1-20240808.144430"
NEOSRV="$F/neoforge-21.1.250-server.jar"; VAN="$M/server-1.21.1-20240808.144430-srg.jar"
API="$F/neoforge-21.1.250-universal.jar"; EXTRA="$M/server-1.21.1-20240808.144430-extra.jar"
YAML=$(realpath "${IGS_PREVIEW_YAML_NEO:?exact unmodified SnakeYAML Engine 2.10 Maven library}")
CP="$NEOSRV:$API:$VAN:$EXTRA:$YAML"
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$F/unix_args.txt")
test -n "$legacy"
IFS=: read -ra libs <<<"$legacy"
for file in "${libs[@]}"; do
  [[ "$file" == libraries/* && "$file" != *..* && -f "$NEO/$file" ]]
  CP="$CP:$NEO/$file"
done
