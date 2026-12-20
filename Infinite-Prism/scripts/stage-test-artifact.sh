#!/usr/bin/env bash
# Copyright (c) 2026 Infinite Gaming Servers
set -euo pipefail

: "${TARGET_ID:?Missing target ID}" "${GRADLE_OUTPUT:?Missing Gradle output directory}"
: "${MOD_METADATA:?Missing mod metadata path}" "${RUNNER_TEMP:?Missing runner temp directory}"
: "${GITHUB_SHA:?Missing commit SHA}" "${GITHUB_RUN_ID:?Missing run ID}" "${GITHUB_RUN_ATTEMPT:?Missing attempt}"

shopt -s nullglob
jars=()
for file in "$GRADLE_OUTPUT"/infinite-prism-"$TARGET_ID"-*.jar; do
  filename=${file##*/}
  version=${filename#"infinite-prism-$TARGET_ID-"}
  [[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+\.jar$ ]] || continue
  jars+=("$file")
done

if (( ${#jars[@]} != 1 )); then
  printf 'Expected one production JAR for %s in %s; found %s\n' "$TARGET_ID" "$GRADLE_OUTPUT" "${#jars[@]}" >&2
  exit 1
fi

jar=${jars[0]}
unzip -tqq "$jar"
unzip -Z1 "$jar" | grep -Fx -- "$MOD_METADATA" >/dev/null

destination="$RUNNER_TEMP/prism-test"
mkdir -- "$destination"
cp -- "$jar" "$destination/"
cd -- "$destination"
filename=${jar##*/}
printf 'commit=%s\nrun_id=%s\nrun_attempt=%s\ntarget=%s\n' \
  "$GITHUB_SHA" "$GITHUB_RUN_ID" "$GITHUB_RUN_ATTEMPT" "$TARGET_ID" > BUILD-INFO.txt
sha256sum -- "$filename" BUILD-INFO.txt > SHA256SUMS.txt
sha256sum --check --strict SHA256SUMS.txt
