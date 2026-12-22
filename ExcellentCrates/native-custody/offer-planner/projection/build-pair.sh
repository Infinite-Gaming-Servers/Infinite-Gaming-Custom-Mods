# Sourced only inside the isolated parent runner, with the exact native SDK, stock JVM and driver already checked.
kind=legacy
if [[ "$target" == neo ]];then kind=modern;fi
sha256sum -c --status projection/SOURCE-INPUTS.sha256
mkdir -p "$tmp/projA" "$tmp/projB"
map_projection(){
 local src=$1 out=$2
 shift 2
 if [[ "$target" == neo ]];then cp "$src" "$out";return;fi
 local args=(--names "$mapping" --threads 2 --lib "$bridge" --lib "$browser/build/named.jar" --lib "$named1" --lib "$named2" --lib "$universal" --lib "$yaml" --lib "$driver" "$@")
 local extras=(); IFS=: read -ra extras <<<"${cp#:}";for file in "${extras[@]}";do args+=(--lib "$file");done
 "$runtime" -Xmx600m -XX:ActiveProcessorCount=2 -jar "$fart" --input "$src" --output "$out" "${args[@]}" >"$tmp/remap.log" 2>&1
}
for n in A B;do
 "$compiler/javac" --release "$release" -proc:none -Xlint:all,-classfile -Werror -cp "$bridge:$abi" -d "$tmp/proj$n" \
    projection/src/dev/igs/recovery/HeldStockReader.java projection/src/dev/igs/crates/preview/NativeStockProjection.java "projection/$kind/dev/igs/crates/preview/StockWire.java"
 "$compiler/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/proj$n-named.jar" -C "$tmp/proj$n" dev -C "$root" COPYING
 map_projection "$tmp/proj$n-named.jar" "$tmp/proj$n.jar"
done
cmp "$tmp/projA.jar" "$tmp/projB.jar"
"$compiler/jar" tf "$tmp/projA.jar" >"$tmp/proj-entries"
if grep -Eq 'StockCases|OfferMatrix|GameTest|\.sql$|net/minecraft/|ProjectionSql|ProjectionRun|mariadb/' "$tmp/proj-entries";then exit 1;fi
grep -Fxq 'dev/igs/crates/preview/NativeStockProjection.class' "$tmp/proj-entries"
grep -Fxq 'dev/igs/recovery/HeldStockReader.class' "$tmp/proj-entries"
echo "PROJECTION-SHA256 $(sha256sum "$tmp/projA.jar" |cut -d' ' -f1)"
if [[ "$profile" == currency ]];then return 0;fi
"$compiler/javac" --release "$release" -proc:none -Xlint:all,-classfile -Werror -cp "$tmp/projA-named.jar:$bridge:$abi:$driver" -d "$tmp/classes" \
 tests/dev/igs/recovery/OfferMatrix.java projection/tests/common/dev/igs/recovery/ProjectionSql.java projection/tests/common/dev/igs/crates/preview/StockCases.java \
 "projection/tests/$kind/dev/igs/crates/preview/ProjectionRun.java"
"$compiler/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/verifier-named.jar" -C "$tmp/classes" dev
map_projection "$tmp/verifier-named.jar" "$tmp/verifier.jar" --lib "$tmp/projA-named.jar"
qa="$tmp/verifier.jar:$tmp/projA.jar"
