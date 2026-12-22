#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
d=$(mktemp -d)
trap 'rm -rf -- "$d"' EXIT
javac --release 17 -Xlint:all -Werror -d "$d" src/main/java/dev/igs/crates/policy/RewardBuckets.java src/test/java/dev/igs/crates/policy/RewardBucketsTest.java
java -cp "$d" dev.igs.crates.policy.RewardBucketsTest
