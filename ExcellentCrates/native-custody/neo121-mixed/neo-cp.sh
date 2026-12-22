#!/usr/bin/env bash
set -euo pipefail
NEO=$(realpath "${IGS_PREVIEW_NEO:?exact NeoForge 21.1.250 installed server}")
J=$(realpath "${IGS_PREVIEW_JDK:?exact Java 21 JDK}")
F="$NEO/libraries/net/neoforged/neoforge/21.1.250"
M="$NEO/libraries/net/minecraft/server/1.21.1-20240808.144430"
NEOSRV="$F/neoforge-21.1.250-server.jar"; VAN="$M/server-1.21.1-20240808.144430-srg.jar"
API="$F/neoforge-21.1.250-universal.jar"; EXTRA="$M/server-1.21.1-20240808.144430-extra.jar"
CP="$NEOSRV:$API:$VAN:$EXTRA"
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$F/unix_args.txt")
test -n "$legacy"
IFS=: read -ra libs <<<"$legacy"
for file in "${libs[@]}"; do
  [[ "$file" == libraries/* && "$file" != *..* && -f "$NEO/$file" ]]
  CP="$CP:$NEO/$file"
done
driver=$(realpath "${NEOW_CONNECTOR:?exact Connector/J 3.5.11 vendor byte source}")
printf '%s  %s\n' \
1808fab692dc44b2d474295d1cdd9f1fe8a7dceab4f594210873646fafdf1359 "$NEOSRV" \
26ca9c40d7e1681190b428583c38816852218e78df3f8bdb60a59a78503aec71 "$VAN" \
1f9cc68fe9ec0416475d34ce76e95a696b9721d5d338168563dab0632c3d2956 "$API" \
42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$driver" | sha256sum --check --status
