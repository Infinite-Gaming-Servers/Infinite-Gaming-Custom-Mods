# Sourced in the isolated offer-planner runner; no schema migration on existing installations.
C=../item-currency
(cd "$C";sha256sum -c --status SOURCE-INPUTS.sha256)
mkdir "$tmp/currencyA" "$tmp/currencyB" "$tmp/cases"
for n in A B;do
 "$compiler/javac" --release "$release" -proc:none -Xlint:all,-classfile -Werror -cp "$tmp/projA-named.jar:$bridge:$abi" -d "$tmp/currency$n" \
  "$C"/src/dev/igs/crates/preview/*.java "$C/native/$kind/dev/igs/crates/preview/ItemCurrencySource.java"
 "$compiler/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/cost$n-named.jar" -C "$tmp/currency$n" dev -C "$root" COPYING
 map_projection "$tmp/cost$n-named.jar" "$tmp/cost$n.jar" --lib "$tmp/projA-named.jar"
done
cmp "$tmp/costA.jar" "$tmp/costB.jar"
echo "CURRENCY-SHA256 $(sha256sum "$tmp/costA.jar"|cut -d' ' -f1)"
"$compiler/javac" --release "$release" -proc:none -Xlint:all,-classfile -Werror -cp "$tmp/costA-named.jar:$tmp/projA-named.jar:$bridge:$abi:$driver" -d "$tmp/cases" \
 tests/dev/igs/recovery/OfferMatrix.java "$C"/tests/common/dev/igs/recovery/CurrencySql.java "$C"/tests/common/dev/igs/crates/preview/CurrencyCases.java \
 "$C/tests/$kind/dev/igs/crates/preview/CurrencyRun.java"
"$compiler/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/currency-tests-named.jar" -C "$tmp/cases" dev
map_projection "$tmp/currency-tests-named.jar" "$tmp/currency-tests.jar" --lib "$tmp/projA-named.jar" --lib "$tmp/costA-named.jar"
qa="$tmp/currency-tests.jar:$tmp/costA.jar:$tmp/projA.jar"
