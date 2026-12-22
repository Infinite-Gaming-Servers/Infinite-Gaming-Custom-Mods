#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
base=$PWD
: "${MARIADB_TOOLS:?pinned signed extracted MariaDB toolchain}" "${CONNECTOR:?pinned MariaDB Connector/J JAR}" "${ORIGINAL_NET_NS:?outer network namespace}"
test "$ORIGINAL_NET_NS" != "$(readlink /proc/self/ns/net)"
python3 loopback.py
tools=$(realpath "$MARIADB_TOOLS");jar=$(realpath "$CONNECTOR")
export LD_LIBRARY_PATH="$tools/usr/lib/x86_64-linux-gnu"
db="$tools/usr/sbin/mariadbd"
printf '%s  %s\n' 23d1d333be984acd6991140c77dddb47b0cca4ab0bdc5f802612b992d15101b5 "$db" | sha256sum -c --status -
printf '%s  %s\n' 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$jar" | sha256sum -c --status -
test "$(git hash-object src/dev/igs/recovery/Maria.java)" = be32453ffc86eac5b1fe12153ea05d0221cce8b3
test "$(git hash-object sql/baseline-install-keys.sql)" = 8a9a810524b33a5de8e4c0df2e4d6b884fba026d
test "$(git hash-object sql/baseline-virtual-open-lab.sql)" = 4d8a057d5fc5952f8976471ed1760b6068545562
mkdir -p "$base/disposable" "$base/proofs"
dir=$(mktemp -d "${TMPDIR:-/tmp}/igs-equal-odds-custody.XXXXXXXX")
dbpid=''
trap 'if [[ -n "$dbpid" ]]; then kill -TERM "$dbpid" 2>/dev/null || :;wait "$dbpid" 2>/dev/null || :;fi;rm -rf -- "$dir"' EXIT
user=()
if [[ "$(id -u)" == 0 ]]; then
   awk '$1==0 && $2!=0 && $3==1 { ok++ } END{exit ok!=1}' /proc/self/uid_map
   user=(--user=root)
fi
sdk=$(realpath "${FABRIC_SDK:?pinned official Fabric SDK}")
candidate=$(realpath "${ADMISSION_CANDIDATE:?exact integrated read-only module}")
printf '%s  %s
' 81e2efe1da28ec7512bcbe3ef5a938fb0d85b158c50c20a68d8f7f6c303edc44 "$candidate" | sha256sum -c --status -
mkdir -p "$dir/classes" "$dir/again" "$dir/fabric"
mapfile -t vendor < <(find "$sdk/libraries" "$sdk/compile-fabric" -type f -name '*.jar'|LC_ALL=C sort)
fabriccp="$candidate:$sdk/server-intermediary.jar:$sdk/launcher-libs/fabric-loader.jar:$sdk/launcher-libs/sponge-mixin.jar:$sdk/mods/fabric-gametest.jar:$jar$(printf ':%s' "${vendor[@]}")"
j=(java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -Xlint:all,-classfile,-options -Werror)
mapfile -t native < <(find src -type f -name '*.java'|LC_ALL=C sort)
for choice in classes again;do
 "${j[@]}" -source 21 -target 21 -cp "$fabriccp" -d "$dir/$choice" "${native[@]}"
 java -m jdk.jartool/sun.tools.jar.Main --create --date=2024-01-01T00:00:00Z --file "$dir/$choice.jar" -C "$dir/$choice" dev -C resources .
done
cmp "$dir/classes.jar" "$dir/again.jar"
sha256sum "$dir/classes.jar"|awk '{print $1 "  native-timer-proof-QA-only.jar"}' > proofs/JAR-SHA256.txt
sha256sum src/dev/igs/recovery/{Maria,MixedCustodyProof}.java sql/*.sql > proofs/SQL-SOURCE-SHA256.txt
cp "$dir/classes.jar" "$base/proofs/private-qa.jar"
echo 'PASS S deterministic private fabric-only native QA rebuild; exact packaged preview/odds module on Fabric classpath' > proofs/build.log
"$tools/usr/bin/mariadb-install-db" --no-defaults "${user[@]}" --basedir="$tools/usr" --datadir="$dir/data" --auth-root-authentication-method=normal     --skip-test-db --socket= --skip-name-resolve --innodb-use-native-aio=0 > "$dir/init.log" 2>&1 || { tail -35 "$dir/init.log";exit 1; }
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost -addext subjectAltName=DNS:localhost     -keyout "$dir/key.pem" -out "$dir/ca.pem" >/dev/null 2>&1
export SLOT_CA="$dir/ca.pem"
export SLOT_PORT=$(python3 -c 'import socket;s=socket.socket();s.bind(("127.0.0.1",0));print(s.getsockname()[1]);s.close()')
export SLOT_ADMIN=$(openssl rand -hex 20) SLOT_APP=$(openssl rand -hex 20) SLOT_AUTH=$(openssl rand -hex 20) SLOT_ISSUER=$(openssl rand -hex 20)
cli=("$tools/usr/bin/mariadb" --no-defaults --protocol=tcp -hlocalhost -P"$SLOT_PORT" --ssl-ca="$SLOT_CA" --ssl-verify-server-cert -uroot)
start(){
 "$db" --no-defaults "${user[@]}" --basedir="$tools/usr" --datadir="$dir/data" --socket= --port="$SLOT_PORT" --bind-address=127.0.0.1     --pid-file="$dir/db.pid" --ssl-cert="$SLOT_CA" --ssl-key="$dir/key.pem" --ssl-ca="$SLOT_CA"     --innodb-flush-log-at-trx-commit=1 --require-secure-transport=ON --skip-name-resolve --innodb-use-native-aio=0 >"$dir/db.log" 2>&1 &
 dbpid=$!
 for _ in {1..100}; do
   if [[ -s "$dir/db.pid" && "$(cat "$dir/db.pid")" == "$dbpid" ]] && "${cli[@]}" -e 'SELECT 1' >/dev/null 2>&1;then return 0;fi
   kill -0 "$dbpid" 2>/dev/null||{ tail -20 "$dir/db.log";return 1; }
   sleep .1
 done
 return 1
}
crash(){
 [[ -n "$dbpid" && "$(cat "$dir/db.pid")" == "$dbpid" && "$(readlink -f "/proc/$dbpid/exe")" == "$(readlink -f "$db")" ]]
 kill -KILL "$dbpid"; local st=0;wait "$dbpid" 2>/dev/null || st=$?
 test "$st" = 137
 dbpid='';rm -f -- "$dir/db.pid"
 start
}
start
"${cli[@]}" < sql/slot-proof.sql > "$dir/bootstrap.log" 2>&1 || { tail -40 "$dir/bootstrap.log";exit 1; }
"${cli[@]}" < sql/mixed-custody.sql > "$dir/mixed-schema.log" 2>&1 || { tail -40 "$dir/mixed-schema.log";exit 1; }

"${cli[@]}" < sql/copied-offer.sql
{
 printf "CREATE USER '%s'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\n" slot_recorder "$SLOT_APP" slot_authority "$SLOT_AUTH" slot_admin "$SLOT_ADMIN" key_issuer "$SLOT_ISSUER"
 echo "GRANT ALL ON igs_slot_custody_qa.* TO 'slot_admin'@'127.0.0.1'; GRANT ALL ON igs_slot_authority_qa.* TO 'slot_admin'@'127.0.0.1';"
 echo "GRANT SELECT ON igs_slot_custody_qa.* TO 'slot_recorder'@'127.0.0.1'; GRANT SELECT ON igs_slot_authority_qa.* TO 'slot_recorder'@'127.0.0.1';"
  echo "GRANT INSERT ON igs_slot_custody_qa.mixed_intent TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_custody_qa.mixed_receipt TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.mixed_receipt TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT SELECT ON igs_slot_custody_qa.* TO 'slot_authority'@'127.0.0.1'; GRANT SELECT ON igs_slot_authority_qa.* TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.mixed_admit TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.mixed_observed TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.stock_ticket TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.stock_release TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.stock_exit_seen TO 'slot_authority'@'127.0.0.1';"


 echo "GRANT SELECT,INSERT ON igs_slot_authority_qa.mixed_issuer TO 'key_issuer'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_custody_qa.copied_item_terms TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_custody_qa.copied_offer_terms TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_custody_qa.weighted_plan TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT INSERT,UPDATE ON igs_slot_authority_qa.weight_catalog TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.weight_identity TO 'slot_authority'@'127.0.0.1';"
} | "${cli[@]}" >/dev/null
s="$dir/fabric"
mkdir -p "$s/mods" "$s/proof"
cp "$candidate" "$s/mods/inactive-admission.jar"
cp "$dir/classes.jar" "$s/mods/native-timer-proof-QA-only.jar"
cp "$sdk/mods/"{fabric-api.jar,fabric-gametest.jar} "$s/mods/"
for path in server.jar libraries versions;do ln -s "$sdk/$path" "$s/$path";done
printf 'eula=false
' >"$s/eula.txt"
printf 'server-ip=127.0.0.1
server-port=0
online-mode=true
' >"$s/server.properties"
phase(){
 local type="$1" wanted="$2" rc=0
 (
  cd "$s"
  export IGS_NATIVE_PHASE="$type" IGS_CATALOG_A="$base/fixtures/review-a.weights" IGS_CATALOG_B="$base/fixtures/review-b.weights"
  timeout 140 java -Xmx950m -XX:ActiveProcessorCount=3 -Digs.crates.native-timer.private-qa=true -Djava.net.preferIPv4Stack=true -Dlog4j2.disableJmx=true    -Dfabric-api.gametest -Dfabric-api.gametest.report-file=proof/report.xml -Dfabric.gameJarPath=server.jar    -cp "$sdk/launcher-libs/*:$jar" net.fabricmc.loader.impl.launch.knot.KnotServer nogui
 ) > "$dir/$type.log" 2>&1 || rc=$?
 grep -E 'PASS N |QA REAL FABRIC JVM HALT' "$dir/$type.log" | sed -E 's/.*(PASS N |QA REAL FABRIC JVM HALT)/\1/' >"proofs/$type.txt" || :
 if [[ "$rc" != "$wanted" ]];then cp "$dir/$type.log" "proofs/debug-$type.log";tail -115 "$dir/$type.log";return 1;fi
 grep -qx eula=false "$s/eula.txt"
 if [[ "$wanted" == 0 ]];then
   grep -q 'All 1 required tests passed' "$dir/$type.log"
   grep -q 'Opening route inactive' "$dir/$type.log"
 elif [[ "$wanted" == 86 ]];then
   grep -q 'QA REAL FABRIC HALT AFTER READ-ONLY ITEM CURRENCY' "$dir/$type.log"
 elif [[ "$wanted" == 85 ]];then
   grep -q 'QA REAL FABRIC HALT AFTER READ-ONLY NATIVE PRICE PROJECTION' "$dir/$type.log"
 elif [[ "$wanted" == 84 ]];then
   grep -q 'QA REAL FABRIC HALT AFTER VERIFIED STOCK RELEASE AND ORDINARY SAVE' "$dir/$type.log"
 else
   grep -q 'QA REAL MIXED FABRIC HALT AFTER THREE STOCK SAVES WITH THIRD RECEIPT PENDING' "$dir/$type.log"
 fi
}
if [[ "${1:-}" == "--item-currency" ]];then
 phase item-currency 86
 mapfile -t stock < <(find "$s" -type f -path '*/playerdata/*.dat*' | LC_ALL=C sort)
 test "${#stock[@]}" = 1; sha256sum "${stock[@]}" > "$dir/item.sha"
 exact_item(){
   test "$("${cli[@]}" -Nse "SELECT CONCAT(crate_id,':',currency_id,':',material,':',cost,':',before_count,':',reward,':',item,':',quantity) FROM igs_slot_custody_qa.copied_item_terms")" = 'garden:igs_metal:minecraft:iron_ingot:3:8:gem:minecraft:diamond:4'
   test "$("${cli[@]}" -Nse "SELECT (SELECT COUNT(*) FROM igs_slot_custody_qa.weighted_plan),(SELECT COUNT(*) FROM igs_slot_custody_qa.copied_offer_terms),(SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_intent),(SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_receipt),(SELECT COUNT(*) FROM igs_slot_authority_qa.mixed_receipt),(SELECT SUM(quantity) FROM igs_slot_custody_qa.virtual_key_balance)")" = "$(printf '1\t0\t0\t0\t0\t2')"
 }
 exact_item; crash; exact_item
 phase item-currency-restart 0;exact_item
 sha256sum -c --status "$dir/item.sha"
 cmp <(printf '%s\n' "${stock[@]}") <(find "$s" -type f -path '*/playerdata/*.dat*'|LC_ALL=C sort)
 for n in $(seq -w 1 20); do test "$(grep -c "^PASS N IC$n " proofs/item-currency.txt)" = 1; done
 for n in 21 22 23 24; do test "$(grep -c "^PASS N IC$n " proofs/item-currency-restart.txt)" = 1; done
 cat proofs/{item-currency,item-currency-restart}.txt;exit 0
fi
if [[ "${1:-}" == "--stock-seam" ]];then
 phase stock-seam 85
 mapfile -t stock < <(find "$s" -type f -path '*/playerdata/*.dat*' | LC_ALL=C sort)
 test "${#stock[@]}" = 1; sha256sum "${stock[@]}" > "$dir/seam.sha"
 exact_read(){
   test "$("${cli[@]}" -Nse "SELECT CONCAT(COUNT(*),':',LOWER(HEX(MIN(base_primary))),':',MAX(award_slot),':',MAX(key_id),':',MAX(quantity)) FROM igs_slot_custody_qa.copied_offer_terms")" = "1:$(cut -d' ' -f1 "$dir/seam.sha"):2:normal:4"
   test "$("${cli[@]}" -Nse "SELECT (SELECT COUNT(*) FROM igs_slot_custody_qa.weighted_plan),(SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_intent),(SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_receipt),(SELECT COUNT(*) FROM igs_slot_authority_qa.mixed_receipt),(SELECT SUM(quantity) FROM igs_slot_custody_qa.virtual_key_balance)")" = "$(printf '1\t0\t0\t0\t2')"
 }
 exact_read; crash; exact_read
 phase stock-seam-restart 0;exact_read
 sha256sum -c --status "$dir/seam.sha"
 cmp <(printf '%s\n' "${stock[@]}") <(find "$s" -type f -path '*/playerdata/*.dat*' | LC_ALL=C sort)
 for n in $(seq -w 1 18);do test "$(grep -c "^PASS N HS$n " proofs/stock-seam.txt)" = 1;done
 test "$(grep -c "^PASS N HS21 " proofs/stock-seam.txt)" = 1
 for n in 19 20;do test "$(grep -c "^PASS N HS$n " proofs/stock-seam-restart.txt)" = 1;done
 cat proofs/{stock-seam,stock-seam-restart}.txt;exit 0
fi
if [[ "$#" != 0 ]];then echo "Expected no arguments, --stock-seam, or --item-currency" >&2;exit 2;fi
phase boot 83
mapfile -t snapshots < <(find "$s" -type f -path '*/playerdata/*.dat*'|LC_ALL=C sort)
test "${#snapshots[@]}" = 2
sha256sum "${snapshots[@]}" >"$dir/native-before.sha"
pri="";old=""
for path in "${snapshots[@]}";do
 case "$path" in
    *.dat) pri="$(sha256sum "$path"|cut -d' ' -f1)";;
    *.dat_old) old="$(sha256sum "$path"|cut -d' ' -f1)";;
    *) exit 1;;
 esac
done
[[ "$pri" =~ ^[0-9a-f]{64}$ && "$old" =~ ^[0-9a-f]{64}$ && "$pri" != "$old" ]]
read_observation(){ "${cli[@]}" -Nse "SELECT CONCAT(LOWER(HEX(primary_bytes)),' ',LOWER(HEX(backup_bytes))) FROM igs_slot_authority_qa.mixed_observed WHERE attempt=(SELECT attempt FROM igs_slot_custody_qa.mixed_intent WHERE generation=3)"; }
count_pairs(){ "${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_receipt a JOIN igs_slot_authority_qa.mixed_receipt b USING(attempt,binding,primary_bytes,backup_bytes)'; }
test "$(read_observation)" = "$pri $old"
test "$(count_pairs)" = 2
test "$("${cli[@]}" -Nse "SELECT GROUP_CONCAT(mode ORDER BY generation) FROM igs_slot_custody_qa.mixed_intent")" = FREE_VIRTUAL,ITEM_COST,ISSUED_KEY
crash
test "$(read_observation)" = "$pri $old"
test "$(count_pairs)" = 2
echo 'PASS S real first Fabric JVM halted after three actual stock saves and final native observation before final receipt; independent MariaDB SIGKILL exit 137 preserved first two pairs only' > proofs/restart.txt
phase resume 84
post_pri=$(sha256sum "${snapshots[0]}"|cut -d' ' -f1)
post_old=$(sha256sum "${snapshots[1]}"|cut -d' ' -f1)
[[ "$post_pri" != "$pri" && "$post_old" != "$old" && "$post_pri" != "$post_old" ]]
verify_exit(){ "${cli[@]}" -Nse "SELECT LOWER(CONCAT(HEX(exit_primary),' ',HEX(planned),' ',HEX(root_primary),' ',HEX(root_backup))) FROM igs_slot_authority_qa.stock_exit_seen"; }
test "$(verify_exit)" = "$post_pri $post_old $pri $old"
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_authority_qa.stock_ticket JOIN igs_slot_authority_qa.stock_release USING(attempt,binding,root_primary,root_backup,old_session,next_session,planned) JOIN igs_slot_authority_qa.stock_exit_seen USING(attempt,binding,root_primary,root_backup,old_session,next_session,planned)')" = 1
sha256sum "${snapshots[@]}" > "$dir/native-exit.sha"
crash
test "$(verify_exit)" = "$post_pri $post_old $pri $old"
phase verify 0
sha256sum -c --status "$dir/native-exit.sha"
echo 'PASS S verified native handoff, ordinary registry save and protected exit persisted through real second Fabric halt 84 and second MariaDB SIGKILL 137; fresh GameTest readback unchanged' >> proofs/restart.txt
test "$(read_observation)" = "$pri $old"
test "$(count_pairs)" = 3
test "$("${cli[@]}" -Nse 'SELECT GROUP_CONCAT(reward_item ORDER BY generation) FROM igs_slot_custody_qa.mixed_intent')" = minecraft:gold_ingot,minecraft:emerald,minecraft:diamond
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.weighted_plan')" = 3
base_clock=$(date -u -d '2026-03-08T05:00:00Z' +%s)
daily_clock=$(date -u -d '2026-03-09T04:00:00Z' +%s)
test "$("${cli[@]}" -Nse 'SELECT GROUP_CONCAT(finished ORDER BY finished) FROM igs_slot_custody_qa.mixed_receipt')" = "$((base_clock*1000+5000)),$((base_clock*1000+15000)),$((base_clock*1000+25000))"
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_intent n JOIN igs_slot_custody_qa.mixed_intent p ON n.prior=p.attempt AND n.owner=p.owner AND n.generation=p.generation+1 JOIN igs_slot_custody_qa.mixed_receipt q ON q.attempt=p.attempt AND q.primary_bytes=n.base')" = 2
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_intent n JOIN igs_slot_authority_qa.mixed_issuer i ON n.serial=i.serial AND n.owner=i.owner AND n.epoch=i.epoch AND n.realm=i.realm AND n.debit_slot=i.key_slot')" = 1
test "$("${cli[@]}" -Nse 'SELECT (SELECT COUNT(*) FROM igs_slot_custody_qa.virtual_open_attempt)+(SELECT COUNT(*) FROM igs_slot_custody_qa.vote_key_receipt)')" = 0
test "$("${cli[@]}" -Nse 'SELECT SUM(quantity) FROM igs_slot_custody_qa.virtual_key_balance')" = 2
test "$("${cli[@]}" -Nse 'SELECT GROUP_CONCAT(daily_until ORDER BY finished) FROM igs_slot_custody_qa.mixed_receipt')" = "$((daily_clock*1000)),0,0"
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_receipt a JOIN igs_slot_authority_qa.mixed_receipt b USING(attempt,binding,primary_bytes,backup_bytes,finished,daily_until)')" = 3
echo 'PASS S independent SQL readback confirms exact first per-owner reward midnight and three paired time-pinned generations without fourth intent' > proofs/timing.txt
printf '%s  last award native primary, preserved protected receipt
%s  last award original immediate backup, preserved protected receipt
%s  ordinary exit current stock primary
%s  ordinary exit backup equals verified handoff save
' "$pri" "$old" "$post_pri" "$post_old" > proofs/GENERATION-SHA256.txt
echo 'PASS S independent launcher matches protected original award pair, stock exit transition and all three exact paired SQL generations under one owner; no fourth mode, duplicate serial, vote or balance change' >> proofs/restart.txt
cat proofs/{build.log,boot.txt,restart.txt,timing.txt,resume.txt,verify.txt}

phase yaml 0
for code in $(seq -w 1 15);do test "$(grep -c "^PASS N CY$code " proofs/yaml.txt)" = 1;done
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.weighted_plan')" = 5
sha256sum -c --status "$dir/native-exit.sha"
# No stock save can appear for the distinct, deliberately offline YAML quote owner.
cmp <(printf '%s\n' "${snapshots[@]}") <(find "$s" -type f -path '*/playerdata/*.dat*' | LC_ALL=C sort)
cat proofs/yaml.txt

crash
phase yaml-replay 0
for code in 16 17 18; do test "$(grep -c "^PASS N CY$code " proofs/yaml-replay.txt)" = 1; done
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.weighted_plan')" = 5
test "$(count_pairs)" = 3
sha256sum -c --status "$dir/native-exit.sha"
cmp <(printf '%s\n' "${snapshots[@]}") <(find "$s" -type f -path '*/playerdata/*.dat*' | LC_ALL=C sort)
test "$("${cli[@]}" -Nse 'SELECT SUM(quantity) FROM igs_slot_custody_qa.virtual_key_balance')" = 5
cat proofs/yaml-replay.txt

for n in $(seq -w 1 16);do test "$(grep -c "^PASS N HO$n " proofs/yaml.txt)" = 1;done
for n in 17 18;do test "$(grep -c "^PASS N HO$n " proofs/yaml-replay.txt)" = 1;done
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.copied_offer_terms')" = 2

for n in $(seq 19 25);do test "$(grep -c "^PASS N HO$n " proofs/yaml.txt)" = 1;done
