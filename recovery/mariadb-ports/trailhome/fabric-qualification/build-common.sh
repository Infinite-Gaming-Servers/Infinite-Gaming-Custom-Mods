#!/usr/bin/env bash
set -euo pipefail
# Run from the patched pinned HuskHomes upstream root, with verified inputs.
: "${JAVA_HOME:?Set JAVA_HOME to the verified Temurin JDK 21 toolchain named in TOOLCHAIN.txt}"
test -f build-input/huskhomes-fabric.jar
mkdir -p build-input/fabric patched-classes
if find patched-classes -type f -print -quit | grep -q .; then
    echo 'Use a fresh patched-classes directory to avoid stale class contamination.' >&2
    exit 1
fi
unzip -oq build-input/huskhomes-fabric.jar 'META-INF/jars/*' -d build-input/fabric
cp="$(find build-input/jars build-input/fabric -type f -name '*.jar' -print | LC_ALL=C sort | paste -sd : -)"
src=common/src/main/java/net/william278/huskhomes
"$JAVA_HOME/bin/javac" --release 17 -classpath "$cp" -processorpath build-input/jars/lombok.jar -d patched-classes  "$src/database/Database.java" "$src/database/MySqlDatabase.java" "$src/database/MariaPendingTransfers.java" "$src/teleport/Teleport.java"
python3 handoff/repack.py
