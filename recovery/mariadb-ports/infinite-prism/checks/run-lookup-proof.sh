#!/usr/bin/env bash
set -euo pipefail
if [[ $# != 2 ]]; then echo 'usage: run-lookup-proof.sh <patched-checkout> <Mojang Gson 2.8.9 JAR>' >&2; exit 2; fi
src="$1/Infinite-Prism/shared/Infinite-Prism/common/src/main/java/com/infinitegamingservers/prism"
gson=$(realpath "$2")
here=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$gson" -d "$tmp/classes" "$src/AuditJournal.java" "$src/LookupSelectors.java" \
  "$here/Prism.java" "$here/LookupChecks.java"
java -cp "$tmp/classes:$gson" com.infinitegamingservers.prism.LookupChecks "$tmp"
