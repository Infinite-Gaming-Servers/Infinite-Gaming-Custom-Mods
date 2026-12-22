#!/usr/bin/env bash
# Local synthetic qualification only. No CA, account credentials, game or DB records loaded from a server.
set -euo pipefail
umask 077
cd "$(dirname "$0")"; root=$PWD
case "${1:-}" in forge119|forge120|neo) target=$1;; *) echo 'expected forge119, forge120 or neo' >&2;exit 2;;esac
case "${2:-offer}" in offer|projection|currency) profile=${2:-offer};;*) echo 'expected offer, projection or currency' >&2;exit 2;;esac
test "${OUTSIDE_NET_NS:?outside network namespace}" != "$(readlink /proc/self/ns/net)"
python3 ../forge119-mixed/loopback.py
sha256sum -c --status SOURCE-INPUTS.sha256
browser=$(realpath "../../native-browser/$target")
driver=$(realpath "${OFFER_CONNECTOR:?exact MariaDB Connector/J 3.5.11}")
dbdir=$(realpath "${OFFER_MARIA:?pinned MariaDB 11.8.9 extracted tools}")
printf '%s  %s\n' 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$driver" \
 23d1d333be984acd6991140c77dddb47b0cca4ab0bdc5f802612b992d15101b5 "$dbdir/usr/sbin/mariadbd" | sha256sum -c --status -
tmp=$(mktemp -d)
db="$dbdir/usr/sbin/mariadbd";pid=''
owns(){
 [[ -n "$pid" && -s "$tmp/db.pid" && "$(cat "$tmp/db.pid")" == "$pid" && "$(readlink -f "/proc/$pid/exe")" == "$(readlink -f "$db")" ]] &&
 tr '\0' '\n' <"/proc/$pid/cmdline"|grep -qFx -- "--datadir=$tmp/data"
}
cleanup(){
 if owns;then kill -TERM "$pid" 2>/dev/null || :;wait "$pid" 2>/dev/null || :;fi
 if [[ -z "$pid" ]] || ! kill -0 "$pid" 2>/dev/null;then rm -rf -- "$tmp";fi
}
trap cleanup EXIT
mkdir "$tmp/classes" "$tmp/session"
if [[ "$target" == neo ]];then
 source "$browser/neo-cp.sh";compiler="$J/bin";runtime="$compiler/java";api="$browser/build/neo-candidate-a.jar";stock="$api:$CP";abi="$stock";release=21
else
 source "$browser/vendor-cp.sh"
 if [[ "$target" == forge119 ]];then yaml=$(realpath "${F119_YAML:?pinned YAML Engine}");else yaml=$(realpath "${F120_YAML:?pinned YAML Engine}");fi
 printf '%s  %s\n' c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37 "$yaml"|sha256sum --check --status -
 compiler="$j21/bin";runtime="$j17/bin/java";release=17;api="$browser/build/candidate-a.jar"
 abi="$browser/build/named.jar:$named1:$named2:$extra:$universal:$yaml$cp";stock="$api:$vanilla:$extra:$universal:$yaml$cp"
fi
(cd "$browser";sha256sum -c --status proofs/MODULE-SHA256.txt)
bridge="$root/build/held-offer-planner.jar"
(cd "$root";sha256sum -c --status build/PLANNER-SHA256.txt)
printf '%s  %s\n' f373a1332bbda1aad921a4f0cb971701eb441b6a50efe5374860a82c402bdcb1 "$bridge" |sha256sum --check --status -
main=dev.igs.crates.preview.OfferRun
if [[ "$profile" == projection || "$profile" == currency ]];then
 source projection/build-pair.sh
 if [[ "$profile" == currency ]];then
  source ../item-currency/build-pair.sh
  main=dev.igs.crates.preview.CurrencyRun
 else main=dev.igs.crates.preview.ProjectionRun;fi
else
"$compiler/javac" --release "$release" -proc:none -Xlint:all,-classfile -Werror -cp "$bridge:$abi:$driver" -d "$tmp/classes" \
 tests/dev/igs/recovery/OfferMatrix.java "loaders/$target/dev/igs/crates/preview/OfferRun.java"
"$compiler/jar" --create --date=2024-01-01T00:00:00Z --file "$tmp/test-named.jar" -C "$tmp/classes" dev
if [[ "$target" == neo ]];then qa="$tmp/test-named.jar";else
 qa="$tmp/test-srg.jar"
 args=(--names "$mapping" --threads 2 --lib "$bridge" --lib "$browser/build/named.jar" --lib "$named1" --lib "$named2" --lib "$universal" --lib "$yaml" --lib "$driver")
 IFS=: read -ra extras <<<"${cp#:}";for file in "${extras[@]}";do args+=(--lib "$file");done
 "$runtime" -Xmx640m -XX:ActiveProcessorCount=2 -jar "$fart" --input "$tmp/test-named.jar" --output "$qa" "${args[@]}" >"$tmp/remap.log" 2>&1
fi
fi
export LD_LIBRARY_PATH="$dbdir/usr/lib/x86_64-linux-gnu"
user=()
if [[ "$(id -u)" == 0 ]];then awk '$1==0&&$2!=0&&$3==1 {n++} END{exit n!=1}' /proc/self/uid_map;user=(--user=root);fi
"$dbdir/usr/bin/mariadb-install-db" --no-defaults "${user[@]}" --basedir="$dbdir/usr" --datadir="$tmp/data" \
 --auth-root-authentication-method=normal --skip-test-db --socket= --skip-name-resolve --innodb-use-native-aio=0 >"$tmp/init.log" 2>&1
for key in good wrong;do
 openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost -addext subjectAltName=DNS:localhost \
 -keyout "$tmp/$key.key" -out "$tmp/$key.crt" >/dev/null 2>&1
done
export OFFER_CA="$tmp/good.crt" OFFER_WRONG_CA="$tmp/wrong.crt"
if [[ "$profile" == projection ]];then export OFFER_READ=$(openssl rand -hex 24);fi
if [[ "$profile" == currency ]];then export CURRENCY_WRITE=$(openssl rand -hex 24) CURRENCY_READ=$(openssl rand -hex 24);fi
export OFFER_PORT=$(python3 -c 'import socket;s=socket.socket();s.bind(("127.0.0.1",0));print(s.getsockname()[1]);s.close()')
export OFFER_WRITE=$(openssl rand -hex 24) OFFER_ADMIN=$(openssl rand -hex 24)
cli=("$dbdir/usr/bin/mariadb" --no-defaults --protocol=tcp -hlocalhost -P"$OFFER_PORT" --ssl-ca="$OFFER_CA" --ssl-verify-server-cert -uroot)
boot_polls=140;phase_timeout=65
# JVM bootstrap and crash recovery share the disposable qualification host. Never reinterpret a timeout as a pass.
if [[ "$profile" == currency ]];then boot_polls=900;phase_timeout=240;fi
start(){
 "$db" --no-defaults "${user[@]}" --basedir="$dbdir/usr" --datadir="$tmp/data" --socket= --port="$OFFER_PORT" --bind-address=127.0.0.1 \
 --pid-file="$tmp/db.pid" --ssl-cert="$OFFER_CA" --ssl-key="$tmp/good.key" --ssl-ca="$OFFER_CA" --innodb-flush-log-at-trx-commit=1 \
 --require-secure-transport=ON --skip-name-resolve --innodb-use-native-aio=0 >>"$tmp/database.log" 2>&1 &
 pid=$!
 for ((poll=0;poll<boot_polls;poll++));do if owns && "${cli[@]}" -e 'SELECT 1' >/dev/null 2>&1;then return 0;fi;kill -0 "$pid" || return 1;sleep .1;done
 echo "Timed out waiting for verified disposable MariaDB" >&2;return 1
}
start
(cd ../forge119-mixed;"${cli[@]}" <sql/slot-proof.sql;"${cli[@]}" <sql/mixed-custody.sql)
if [[ "$profile" == currency ]];then "${cli[@]}" <../item-currency/sql/item-cost.sql;fi
{
 printf "CREATE USER 'offer_writer'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\n" "$OFFER_WRITE"
 printf "CREATE USER 'offer_admin'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\n" "$OFFER_ADMIN"
 echo "GRANT ALL ON igs_slot_custody_qa.* TO 'offer_admin'@'127.0.0.1';GRANT ALL ON igs_slot_authority_qa.* TO 'offer_admin'@'127.0.0.1';"
 echo "GRANT SELECT ON igs_slot_custody_qa.* TO 'offer_writer'@'127.0.0.1';GRANT SELECT ON igs_slot_authority_qa.* TO 'offer_writer'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_custody_qa.weighted_plan TO 'offer_writer'@'127.0.0.1';"
 if [[ "$profile" == projection ]];then
  printf "CREATE USER 'offer_reader'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\n" "$OFFER_READ"
  for table in weighted_plan virtual_key_balance mixed_intent virtual_open_attempt slot_reservation crate_realm crate_world_epoch;do
   printf "GRANT SELECT ON igs_slot_custody_qa.%s TO 'offer_reader'@'127.0.0.1';\n" "$table"
  done
  for table in weight_identity weight_catalog gate_epoch;do
   printf "GRANT SELECT ON igs_slot_authority_qa.%s TO 'offer_reader'@'127.0.0.1';\n" "$table"
  done
 fi
 if [[ "$profile" == currency ]];then
  printf "CREATE USER 'currency_plan'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\n" "$CURRENCY_WRITE"
  printf "CREATE USER 'currency_read'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\n" "$CURRENCY_READ"
  for who in currency_read currency_plan;do
   for t in copied_item_authority copied_item_terms weighted_plan crate_realm crate_world_epoch;do printf "GRANT SELECT ON igs_slot_custody_qa.%s TO '%s'@'127.0.0.1';\n" "$t" "$who";done
   for t in weight_identity weight_catalog gate_epoch;do printf "GRANT SELECT ON igs_slot_authority_qa.%s TO '%s'@'127.0.0.1';\n" "$t" "$who";done
  done
  for t in mixed_intent slot_reservation virtual_open_attempt;do printf "GRANT SELECT ON igs_slot_custody_qa.%s TO 'currency_plan'@'127.0.0.1';\n" "$t";done
  for t in copied_item_terms weighted_plan;do printf "GRANT INSERT ON igs_slot_custody_qa.%s TO 'currency_plan'@'127.0.0.1';\n" "$t";done
 fi
} | "${cli[@]}"
phase(){
 local name=$1
 (cd "$tmp/session";timeout "$phase_timeout" "$runtime" -Xmx560m -XX:ActiveProcessorCount=2 -Dlog4j2.disableJmx=true -cp "$qa:$bridge:$stock:$driver" "$main" "$name" "$tmp/session") >"$tmp/$name.log" 2>&1 ||
 { echo "Native/SQL phase failed: $name" >&2;grep -E 'PASS [OQSC]|Exception|Error|at dev\.igs' "$tmp/$name.log" |tail -25 || :;return 1; }
 grep -Eo '(PASS (OA|QP|SN|SP|CN|CS)[0-9]+ .+|CANONICAL [a-f0-9]{64})' "$tmp/$name.log"|sed -E 's/\x1b\[[0-9;]*m//g;s/[[:space:]]+$//'
}
phase before
owns || { echo "Fixture DB ownership changed; refusing hard-stop" >&2;exit 1; }
kill -KILL "$pid";st=0;wait "$pid" 2>/dev/null||st=$?;test "$st" = 137 || { echo "Expected hard stop, got $st" >&2;exit 1; }
pid='';rm -f -- "$tmp/db.pid"
start
phase after
