#!/bin/sh
set -eu
cd "$(dirname "$0")"
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT HUP INT TERM
"${JAVAC:-javac}" --release 17 -Xlint:all -Werror -d "$build" src/igs/skillwork/XpStore.java \
  src/main/java/igs/skillwork/AwardWorker.java src/main/java/igs/skillwork/GatheringCatalog.java tests/WorkerChecks.java
"${JAVA:-java}" -cp "$build" igs.skillwork.WorkerChecks
