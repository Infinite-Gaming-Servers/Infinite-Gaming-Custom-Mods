#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${FABRIC_COMPILE_CLASSPATH:?intermediary Fabric 1.21.1 compilation classpath}" "${SNAKEYAML_ENGINE_JAR:?SnakeYAML Engine 2.10 jar}"
printf '%s  %s\n' 07cdaaa52401f4b4986f25d342e63690385193e367ba129a48351a5b953a8ef8 "$SNAKEYAML_ENGINE_JAR" | sha256sum --check --status
d=$(mktemp -d)
trap 'rm -rf -- "$d"' EXIT
mkdir -p "$d/classes" "$d/pkg/META-INF/jars" build
cp "$SNAKEYAML_ENGINE_JAR" "$d/pkg/META-INF/jars/snakeyaml-engine-2.10.jar"
mapfile -t sources < <(find src/main/java -name '*.java' | LC_ALL=C sort)
javac --release 21 -proc:none -Xlint:all,-classfile -Werror -cp "$FABRIC_COMPILE_CLASSPATH:$SNAKEYAML_ENGINE_JAR" -d "$d/classes" "${sources[@]}"
jar --create --date=2024-01-01T00:00:00Z --file build/igs-crates-fabric.jar -C "$d/classes" dev -C src/main/resources fabric.mod.json -C "$d/pkg" META-INF/jars/snakeyaml-engine-2.10.jar -C . COPYING
sha256sum build/igs-crates-fabric.jar
