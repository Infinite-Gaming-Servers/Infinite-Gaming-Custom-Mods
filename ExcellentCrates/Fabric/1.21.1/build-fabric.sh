#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
lp=$(realpath "${LUCKPERMS_API_JAR:?LuckPerms API 5.4 compile-only jar}")
printf '%s  %s\n' 086e3971ea63c0b5ad567881b2dfd955acbbffa24fe85ceac8abf54b114ce986 "$lp" | sha256sum -c --status -
: "${FABRIC_COMPILE_CLASSPATH:?intermediary Fabric 1.21.1 compilation classpath}" "${SNAKEYAML_ENGINE_JAR:?SnakeYAML Engine 2.10 jar}"
d=$(mktemp -d)
trap 'rm -rf -- "$d"' EXIT
mkdir -p "$d/classes" "$d/pkg/META-INF/jars" build
python3 tools/wrap_yaml.py "$SNAKEYAML_ENGINE_JAR" "$d/pkg/META-INF/jars/snakeyaml-engine-2.10.jar"
mapfile -t sources < <(find src/main/java -name '*.java' | LC_ALL=C sort)
javac --release 21 -proc:none -Xlint:all,-classfile -Werror -cp "$FABRIC_COMPILE_CLASSPATH:$SNAKEYAML_ENGINE_JAR:$lp" -d "$d/classes" "${sources[@]}"
jar --create --date=2024-01-01T00:00:00Z --file build/igs-crates-fabric.jar -C "$d/classes" dev -C src/main/resources fabric.mod.json -C "$d/pkg" META-INF/jars/snakeyaml-engine-2.10.jar -C . COPYING -C . licenses
sha256sum build/igs-crates-fabric.jar
