#!/usr/bin/env bash
# Disposable Linux environment only. JDK21=JDK directory, FABRIC_REFERENCE=Fabric module
# built at 4460313, FABRIC_SDK_CP=official intermediary game/libs + SnakeYAML Engine,
# NEO_PREVIOUS=previous candidate, NEO_CURRENT=revised candidate. Supply the same
# IGS_PREVIEW_NEO, IGS_PREVIEW_JDK and IGS_PREVIEW_YAML_NEO that neo/build.sh uses.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
root=$PWD
test "${OUTSIDE_NET_NS:?initial network namespace link}" != "$(readlink /proc/self/ns/net)"
python3 ../neo/loopback.py
j=$(realpath "${JDK21:?Java 21 JDK}")/bin
fab=$(realpath "${FABRIC_REFERENCE:?pinned Fabric candidate}")
prev=$(realpath "${NEO_PREVIOUS:?pinned prior candidate}")
now=$(realpath "${NEO_CURRENT:?pinned revised candidate}")
printf '%s  %s\n' f4db7f83826896e26d57581646bb4d78c248acc7f24300ff412df022fcba7def "$fab" \
 c3cb663c36e27d5e41f3be4400010e0077c7c5f193ec33fd81ba8a427e02897a "$prev" |sha256sum -c --status -
case "$(sha256sum "$now" | cut -d' ' -f1)" in
 0c3dd9a0d1784c9895f6086a80d05c44f19ccdafe5f504aac01153a359f288c0|1fcb56330c7254fbd35dd78ada3f9961a0288e977572a2adff4ad3bce21bab6e) ;;
 *) echo 'Unexpected revised NeoForge module' >&2;exit 2;;
esac
fcp="$fab:${FABRIC_SDK_CP:?absolute Fabric runtime/compile classpath including the YAML dependency}"
source ../neo/neo-cp.sh
dir=$(mktemp -d);trap 'rm -rf -- "$dir"' EXIT
mkdir "$dir/classes"
"$j/javac" --release 21 -proc:none -cp "$fcp" -d "$dir/classes" tests/dev/igs/crates/preview/CatalogueOddsContract.java comparison/FabricOddsComparison.java
"$j/javac" --release 21 -proc:none -cp "$prev:$CP:$dir/classes" -d "$dir/classes" comparison/LegacyNeoDisplayComparison.java
cd "$dir"
"$j/java" -cp "$dir/classes:$fcp" dev.igs.crates.preview.FabricOddsComparison
for generation in prev now;do
 if [[ "$generation" == prev ]];then shown=0.000001;bits=0x1.01b2b29a4692bp-26;else shown=0.000002;bits=0x1.01b2b29a4692cp-26;fi
 "$j/java" -Xmx500m -XX:ActiveProcessorCount=2 -cp "$dir/classes:${!generation}:$CP" dev.igs.crates.preview.LegacyNeoDisplayComparison "$shown" "$bits"
done
