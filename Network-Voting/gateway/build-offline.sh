#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
: "${JAVA_HOME:?Specify JDK 21}"
root="$PWD"
mkdir -p work/gateway/build
x=$(mktemp -d /tmp/igs-vote-rebuild-b.XXXXXXXX)
trap 'rm -rf -- "$x"' EXIT
mkdir "$x"/{source,upstream,product}
vendor=$(realpath "${VOTE_VENDOR:?directory with the ten pinned Maven JARs only}")
(cd "$vendor";sha256sum -c --strict "$root/checkpoint/gateway/dependency-sha256.txt")
mapfile -t jars < <(awk '{print $2}' checkpoint/gateway/dependency-sha256.txt)
cp=""
for n in "${jars[@]}"; do cp="${cp:+$cp:}$vendor/$n"; done
(cd ..;sha256sum -c --strict --status UPSTREAM-JAVA.sha256)
mapfile -t upstream < <(find ../upstream/NuVotifier/{api,common}/src/main/java -name '*.java' | LC_ALL=C sort)
mapfile -t product < <(find work/src work/gateway/src -name '*.java' -type f | LC_ALL=C sort)
"$JAVA_HOME/bin/javac" --release 17 -cp "$cp" -d "$x/upstream" "${upstream[@]}"
"$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -cp "$cp:$x/upstream" -d "$x/product" "${product[@]}"
"$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z --file work/gateway/build/gateway.jar \
    --main-class dev.igs.recovery.gateway.GatewayMain -C "$x/product" . -C schema mariadb-11.8-layouts.txt \
    -C work/sql upgrade-key-holds.sql -C work/sql upgrade-realm-key-fence.sql
"$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z --file work/gateway/build/nuvotifier-core.jar -C "$x/upstream" .
sha256sum work/gateway/build/gateway.jar work/gateway/build/nuvotifier-core.jar
