#!/usr/bin/env bash
# Detached public 6385de3 Fabric registry/price reference only; no real server or EULA.
set -euo pipefail
umask 077
here=$(cd "$(dirname "$0")" && pwd); sdk=$(realpath "${FABRIC_SDK:?intermediary Fabric 1.21.1 toolchain}")
jar=$(realpath "${FABRIC_REFERENCE:?pinned public 6385de3 build}");java=$(realpath "${PLANNER_JDK:?JDK 21}")/bin
yaml=$(realpath "${F119_YAML:?SnakeYAML Engine 2.10}"); printf '%s  %s\n' 81e2efe1da28ec7512bcbe3ef5a938fb0d85b158c50c20a68d8f7f6c303edc44 "$jar" c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37 "$yaml"|sha256sum --check --status -
test "${OUTSIDE_NET_NS:?outside namespace}" != "$(readlink /proc/self/ns/net)"
cp="$jar:$yaml:$sdk/server-intermediary.jar:$sdk/launcher-libs/fabric-loader.jar"
while IFS= read -r f;do cp="$cp:$f";done < <(find "$sdk/libraries" -type f -name '*.jar' |LC_ALL=C sort)
tmp=$(mktemp -d);trap 'rm -rf -- "$tmp"' EXIT
"$java/javac" --release 21 -proc:none -cp "$cp" -d "$tmp" "$here/FabricCurrencyOracle.java"
(cd "$tmp";"$java/java" -Xmx550m -XX:ActiveProcessorCount=2 -cp "$tmp:$cp" dev.igs.crates.preview.FabricCurrencyOracle "$tmp/copy")
