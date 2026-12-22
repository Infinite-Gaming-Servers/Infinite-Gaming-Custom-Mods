#!/usr/bin/env bash
# Compile against already-provisioned, legally obtained development dependencies.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
: "${JAVA_HOME:?Java 21 JDK required}"
: "${MC_INTERMEDIARY:?Path to Fabric Loader remapped Minecraft 1.21.1 dedicated-server jar}"
: "${FABRIC_COMPILE_CP:?Fabric modules, Mixin, MixinExtras and game/library compile classpath required}"
: "${MARIADB_CONNECTOR:?Path to unmodified mariadb-java-client-3.5.11.jar required}"
test "$(sha256sum "$MC_INTERMEDIARY" |cut -d' ' -f1)" = a3b762e1b47921a89eb3dfb1c3211d6d4217d320b00d9c7428d90448feab3343
test "$(sha256sum "$MARIADB_CONNECTOR" |cut -d' ' -f1)" = 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4
mkdir -p build
d=$(mktemp -d build/work.XXXXXX)
trap 'rm -rf -- "$d"' EXIT
mkdir -p "$d/classes" "$d/resources/vendor"
cp -R src/main/resources/. "$d/resources/"
cp "$MARIADB_CONNECTOR" "$d/resources/vendor/mariadb-java-client-3.5.11.jar"
common=../../Common/1.21.1/src/main/java/igs/skillwork/GatheringCatalog.java
test -s "$common"
mapfile -t src < <(find src/main/java -name '*.java' | LC_ALL=C sort)
"$JAVA_HOME/bin/javac" -proc:none -Xlint:all -Werror -cp "$MC_INTERMEDIARY:$FABRIC_COMPILE_CP" -d "$d/classes" "$common" "${src[@]}"
"$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z --file "$d/skillwork-fabric.jar" -C "$d/classes" . -C "$d/resources" .
mv "$d/skillwork-fabric.jar" build/skillwork-fabric.jar
