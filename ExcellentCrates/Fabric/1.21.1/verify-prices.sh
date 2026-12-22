#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${FABRIC_COMPILE_CLASSPATH:?intermediary Fabric 1.21.1 compilation classpath}" "${SNAKEYAML_ENGINE_JAR:?SnakeYAML Engine 2.10 jar}"
bash build-fabric.sh
test_classes=$(mktemp -d)
trap 'rm -rf -- "$test_classes"' EXIT
classpath="build/igs-crates-fabric.jar:$FABRIC_COMPILE_CLASSPATH:$SNAKEYAML_ENGINE_JAR"
javac --release 21 -proc:none -Xlint:all,-classfile -Werror -cp "$classpath" -d "$test_classes" \
  src/test/java/dev/igs/crates/preview/PricePreviewTest.java
java -cp "$test_classes:$classpath" dev.igs.crates.preview.PricePreviewTest
