#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
source neo-cp.sh
mkdir -p build/{classes,tests} logs
mapfile -t srcs < <(find src -name '*.java' | LC_ALL=C sort)
mapfile -t tests < <(find tests -name '*.java' | LC_ALL=C sort)
opt=(--release 21 -proc:none -Xlint:all,-classfile -Werror)
"$J/bin/javac" "${opt[@]}" -cp "$CP" -d build/classes "${srcs[@]}"
for suffix in a b; do
 (
 cd build/classes
 find dev -name '*.class' | LC_ALL=C sort >../entries
 "$J/bin/jar" --create --date=2024-01-01T00:00:00Z --file "../witness-$suffix.jar" @../entries -C ../../resources META-INF
 )
done
cmp build/witness-a.jar build/witness-b.jar
"$J/bin/javac" "${opt[@]}" -cp "build/witness-a.jar:$CP:$driver" -d build/tests "${tests[@]}"
(
 cd build/tests
 find dev -name '*.class' | LC_ALL=C sort >../test-entries
 "$J/bin/jar" --create --date=2024-01-01T00:00:00Z --file ../witness-test.jar @../test-entries
)
python3 ../../verification/crates_boundaries.py archive neo121-mixed build/witness-a.jar --javap "$J/bin/javap"
sha256sum build/witness-{a,b,test}.jar |tee logs/EXACT.txt
"$J/bin/jar" tf build/witness-a.jar >logs/JAR-ENTRIES.txt
