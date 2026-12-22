#!/usr/bin/env bash
# Detached codec/SQL only. No dedicated server, login, migrations on live data, or game writes.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
q=$PWD; c=$(realpath ../..); b=$(realpath ../../../native-browser/neo)
source "$b/neo-cp.sh"
printf '%s  %s\n' 1808fab692dc44b2d474295d1cdd9f1fe8a7dceab4f594210873646fafdf1359 "$NEOSRV" \
  1f9cc68fe9ec0416475d34ce76e95a696b9721d5d338168563dab0632c3d2956 "$API" \
  26ca9c40d7e1681190b428583c38816852218e78df3f8bdb60a59a78503aec71 "$VAN" \
  c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37 "$YAML" |sha256sum -c --status -
driver=$(realpath "${OFFER_CONNECTOR:?pinned unmodified 3.5.11}"); bridge="$c/offer-planner/build/held-offer-planner.jar"
printf '%s  %s\n' 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$driver" f373a1332bbda1aad921a4f0cb971701eb441b6a50efe5374860a82c402bdcb1 "$bridge" |sha256sum -c --status -
(cd "$b"; sha256sum -c --status proofs/MODULE-SHA256.txt)
(cd "$c/offer-planner"; sha256sum -c --status projection/SOURCE-INPUTS.sha256)
(cd "$c/item-currency"; sha256sum -c --status SOURCE-INPUTS.sha256)
tmp=$(mktemp -d);trap 'rm -rf -- "$tmp"' EXIT; mkdir "$tmp/api" "$tmp/tests"
p="$c/offer-planner/projection"; item="$c/item-currency"
opts=(--release 21 -Xlint:all,-classfile -Werror -proc:none)
api="$bridge:$b/build/neo-candidate-a.jar:$CP:$driver"
"$J/bin/javac" "${opts[@]}" -cp "$api" -d "$tmp/api" "$p/src/dev/igs/crates/preview/NativeStockProjection.java" \
  "$p/src/dev/igs/recovery/HeldStockReader.java" "$p/modern/dev/igs/crates/preview/StockWire.java" \
  "$item"/src/dev/igs/crates/preview/*.java "$item/native/modern/dev/igs/crates/preview/ItemCurrencySource.java" \
  src/dev/igs/crates/preview/PaidParentInspector.java
"$J/bin/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/inspector.jar" -C "$tmp/api" dev -C .. COPYING
"$J/bin/javac" "${opts[@]}" -cp "$tmp/inspector.jar:$api" -d "$tmp/tests" "$c/offer-planner/tests/dev/igs/recovery/OfferMatrix.java" \
  "$item/tests/common/dev/igs/recovery/CurrencySql.java" "$item/tests/common/dev/igs/crates/preview/CurrencyCases.java" tests/dev/igs/crates/preview/PaidParentCheck.java
"$J/bin/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/tests.jar" -C "$tmp/tests" dev
export PROBE_CP="$tmp/tests.jar:$tmp/inspector.jar:$api" PROBE_JAVA="$J/bin/java"
PYTHONDONTWRITEBYTECODE=1 python3 native-neo.py "${OFFER_MARIA:?exact MariaDB 11.8.9 toolkit}"
