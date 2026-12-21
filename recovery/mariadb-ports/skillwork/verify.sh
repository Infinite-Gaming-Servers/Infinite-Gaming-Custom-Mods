#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
"${JAVAC:-javac}" --release 17 -Xlint:all -Werror -d "$OUT" src/igs/skillwork/XpStore.java tests/Checks.java
if [ "${1:-}" = "--fixture" ]; then
    : "${MARIADB_CONNECTOR_JAR:?Use the independently verified Connector/J jar}"
    "${JAVA:-java}" -cp "$OUT:$MARIADB_CONNECTOR_JAR" Checks --fixture
else
    "${JAVA:-java}" -cp "$OUT" Checks
fi
