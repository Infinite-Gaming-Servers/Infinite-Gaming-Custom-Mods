#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?Path to JDK 21 (output targets Java 17)}"
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p gateway/vendor gateway/build "$tmp/source" "$tmp/upstream" "$tmp/product"
archive="$tmp/nuvotifier.tar.gz"
curl --proto '=https' -fSsL --retry 2 --connect-timeout 8 --max-time 45 \
    https://codeload.github.com/NuVotifier/NuVotifier/tar.gz/9d69da2dab29950158b19463f96662ae7bce52ab -o "$archive"
printf '%s  %s\n' 7185ef1f846caefdb782750a1f7820a3cc0c980836da94ece58792d7fd42bd86 "$archive" | sha256sum -c --status -
tar xf "$archive" -C "$tmp/source" --strip-components=1
while IFS= read -r path; do
    name=${path##*/}
    if [[ ! -f gateway/vendor/$name ]]; then
        curl --proto '=https' -fSsL --retry 2 --connect-timeout 8 --max-time 45 "https://repo.maven.apache.org/maven2/$path" -o "$tmp/$name"
        mv -- "$tmp/$name" "gateway/vendor/$name"
    fi
done < gateway/dependency-coordinates.txt
(cd gateway/vendor; sha256sum -c ../dependency-sha256.txt)
if [[ $(find gateway/vendor -maxdepth 1 -name '*.jar' | wc -l) -ne $(wc -l < gateway/dependency-coordinates.txt) ]]; then
    echo "Unexpected dependency in gateway/vendor." >&2; exit 1
fi
mapfile -t upstream < <(find "$tmp/source/api/src/main/java" "$tmp/source/common/src/main/java" -name '*.java' -type f | LC_ALL=C sort)
mapfile -t product < <(find src gateway/src -name '*.java' -type f | LC_ALL=C sort)
"$JAVA_HOME/bin/javac" --release 17 -cp 'gateway/vendor/*' -d "$tmp/upstream" "${upstream[@]}"
"$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -cp "gateway/vendor/*:$tmp/upstream" -d "$tmp/product" "${product[@]}"
"$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z --file gateway/build/gateway.jar \
    --main-class dev.igs.recovery.gateway.GatewayMain -C "$tmp/product" .
"$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z --file gateway/build/nuvotifier-core.jar -C "$tmp/upstream" .
sha256sum gateway/build/gateway.jar gateway/build/nuvotifier-core.jar
