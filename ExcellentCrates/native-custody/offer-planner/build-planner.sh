#!/usr/bin/env bash
# Offline Java 17 service library. No loader SDK, JDBC driver, YAML parser or gameplay hooks are bundled.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
j=$(realpath "${PLANNER_JDK:?Java 21 compiler used with --release 17}")/bin
api=$(realpath "${PLANNER_API_JAR:?compiled Forge 1.19.2 native-browser API from this checkpoint}")
printf '%s  %s\n' 8a0fca8fde976da73618293effd2fbbeb8bb3dbb379206f2834277a34205944f "$api" | sha256sum -c --status -
sha256sum -c --status SOURCE-INPUTS.sha256
tmp=$(mktemp -d);trap 'rm -rf -- "$tmp"' EXIT
mkdir -p build
core=../forge119-mixed/tests/dev/igs/recovery
for n in a b;do
 mkdir "$tmp/$n"
 "$j/javac" --release 17 -proc:none -Xlint:all,-classfile -Werror -cp "$api" -d "$tmp/$n" \
  src/dev/igs/recovery/NativeOfferPlanner.java compat/dev/igs/recovery/WeightedPolicy.java "$core/MixedCustodyProof.java" "$core/Maria.java"
 "$j/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/$n.jar" -C "$tmp/$n" dev -C ../../native-browser/forge119 COPYING
done
cmp "$tmp/a.jar" "$tmp/b.jar"
python3 ../../verification/crates_boundaries.py archive offer-planner "$tmp/a.jar"
cp "$tmp/a.jar" build/held-offer-planner.jar
sha256sum build/held-offer-planner.jar |tee build/PLANNER-SHA256.txt
