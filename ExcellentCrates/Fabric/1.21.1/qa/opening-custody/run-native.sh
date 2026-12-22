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
' 958a4e49307c269cc7be01ccdd41b1f2560fc2907eaa3a3deb1446d48a97f832 "$candidate" | sha256sum -c --status -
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
stock_secret=$(openssl rand -hex 20); export -n stock_secret # never exported to a game JVM
"${cli[@]}" < sql/slot-proof.sql > "$dir/bootstrap.log" 2>&1 || { tail -40 "$dir/bootstrap.log";exit 1; }
"${cli[@]}" < sql/mixed-custody.sql > "$dir/mixed-schema.log" 2>&1 || { tail -40 "$dir/mixed-schema.log";exit 1; }

"${cli[@]}" < sql/copied-offer.sql
"${cli[@]}" < sql/opening-save.sql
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
 if [[ "${1:-}" == --copied-save-* ]];then
   echo "GRANT INSERT ON igs_slot_custody_qa.copied_open_hold TO 'slot_recorder'@'127.0.0.1'; GRANT INSERT ON igs_slot_custody_qa.copied_open_receipt TO 'slot_recorder'@'127.0.0.1';"
   echo "GRANT INSERT ON igs_slot_authority_qa.copied_open_receipt TO 'slot_recorder'@'127.0.0.1';"
   echo "GRANT INSERT ON igs_slot_authority_qa.copied_open_request TO 'slot_authority'@'127.0.0.1';"
   printf "CREATE USER 'stock_witness'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\\n" "$stock_secret"
   echo "GRANT SELECT(attempt,owner,binding,prior_bytes) ON igs_slot_custody_qa.copied_open_hold TO 'stock_witness'@'127.0.0.1'; GRANT INSERT ON igs_slot_authority_qa.copied_open_observed TO 'stock_witness'@'127.0.0.1';"
   if [[ "$1" == --copied-save-item-chain || "$1" == --copied-save-item-repeat ]];then
     echo "GRANT INSERT ON igs_slot_custody_qa.copied_open_lineage TO 'slot_recorder'@'127.0.0.1';"
   fi
   if [[ "$1" == --copied-save-virtual* ]];then
     echo "GRANT UPDATE(quantity),DELETE ON igs_slot_custody_qa.virtual_key_balance TO 'slot_recorder'@'127.0.0.1';"
   fi
 fi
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
 local type="$1" wanted="$2" rc=0 seconds=140 threads=3 heap=950m
 if [[ "$type" == copied-save-* || "$type" == bundle-preview ]];then seconds=300;threads=2;heap=680m;fi
 (
  cd "$s"
  export IGS_NATIVE_PHASE="$type" IGS_CATALOG_A="$base/fixtures/review-a.weights" IGS_CATALOG_B="$base/fixtures/review-b.weights"
  timeout "$seconds" java -Xmx"$heap" -XX:ActiveProcessorCount="$threads" -Digs.crates.native-timer.private-qa=true -Djava.net.preferIPv4Stack=true -Dlog4j2.disableJmx=true    -Dfabric-api.gametest -Dfabric-api.gametest.report-file=proof/report.xml -Dfabric.gameJarPath=server.jar    -cp "$sdk/launcher-libs/*:$jar" net.fabricmc.loader.impl.launch.knot.KnotServer nogui
 ) > "$dir/$type.log" 2>&1 || rc=$?
 grep -E 'PASS N |QA REAL FABRIC JVM HALT' "$dir/$type.log" | sed -E 's/.*(PASS N |QA REAL FABRIC JVM HALT)/\1/' >"proofs/$type.txt" || :
 if [[ "$rc" != "$wanted" ]];then cp "$dir/$type.log" "proofs/debug-$type.log";tail -115 "$dir/$type.log";return 1;fi
 grep -qx eula=false "$s/eula.txt"
 if [[ "$wanted" == 0 ]];then
   grep -q 'All 1 required tests passed' "$dir/$type.log"
   grep -q 'Opening route inactive' "$dir/$type.log"
 elif [[ "$wanted" == 87 ]];then grep -q 'QA COPIED OPEN AFTER NATIVE SAVE BEFORE DATABASE OBSERVATION' "$dir/$type.log"
 elif [[ "$wanted" == 88 ]];then grep -q 'QA COPIED OPEN AFTER BOTH RECEIPTS' "$dir/$type.log"
 elif [[ "$wanted" == 89 ]];then grep -q 'QA COPIED OPEN BEFORE NATIVE SAVE' "$dir/$type.log"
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
if [[ "${1:-}" == --bundle-preview ]];then
   phase bundle-preview 0
   for n in $(seq -w 1 21);do test "$(grep -c "^PASS N BP$n " proofs/bundle-preview.txt)" = 1;done
   for n in $(seq -w 1 15);do test "$(grep -c "^PASS N BO$n " proofs/bundle-preview.txt)" = 1;done
   test -z "$(find "$s" -type f -path '*/playerdata/*.dat*' -print -quit)"
   test "$("${cli[@]}" -Nse 'SELECT (SELECT COUNT(*) FROM igs_slot_custody_qa.weighted_plan),(SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_hold),(SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_receipt),(SELECT COUNT(*) FROM igs_slot_custody_qa.virtual_key_balance)')" = "$(printf '0\t0\t0\t0')"
   cat proofs/bundle-preview.txt;exit 0
fi
if [[ "${1:-}" == --copied-save-item-chain || "${1:-}" == --copied-save-item-repeat ]];then
   stem="${1#--}"
   witness=("$tools/usr/bin/mariadb" --no-defaults --protocol=tcp -hlocalhost -P"$SLOT_PORT" --ssl-ca="$SLOT_CA" --ssl-verify-server-cert -ustock_witness)
   observe_current(){
      mapfile -t pair < <(find "$s" -type f -path '*/playerdata/*.dat*'|LC_ALL=C sort)
      test "${#pair[@]}" = 2 && test "${pair[0]}" = "${pair[1]%_old}" || return 1
      current=$(sha256sum "${pair[0]}"|cut -d' ' -f1);backup=$(sha256sum "${pair[1]}"|cut -d' ' -f1)
      test "$current" != "$backup" || return 1
      test "$(MYSQL_PWD="$stock_secret" "${witness[@]}" -Nse "INSERT INTO igs_slot_authority_qa.copied_open_observed(attempt,owner,binding,prior_bytes,after_bytes) SELECT attempt,owner,binding,prior_bytes,UNHEX('$current') FROM igs_slot_custody_qa.copied_open_hold WHERE prior_bytes=UNHEX('$backup'); SELECT ROW_COUNT()")" = 1
   }
   phase "$stem-begin" 87;observe_current;first="$current";crash
   phase "$stem-firstcommit" 88;crash; if [[ "$stem" == *-chain ]];then sleep 6;fi
   phase "$stem-second" 87;observe_current;test "$backup" = "$first";sha256sum "${pair[@]}" >"$dir/chain-final.sha";crash
   if [[ "$stem" == *-repeat ]];then
      frozen(){ "${cli[@]}" -Nse "SELECT a.generation,HEX(a.attempt),HEX(a.binding),x.reward,x.rarity,x.item,x.quantity FROM igs_slot_custody_qa.weighted_plan a JOIN igs_slot_custody_qa.copied_item_terms x USING(attempt,owner,binding) ORDER BY a.generation"; }
      frozen >"$dir/first-two";test "$(wc -l <"$dir/first-two")" = 2
      phase "$stem-thirdcap" 88;crash
      # Use real elapsed database time. Neither test clock nor session timestamp overrides are used.
      for _ in {1..160};do old=$("${cli[@]}" -Nse 'SELECT TIMESTAMPDIFF(SECOND,GREATEST(r.recorded_at,m.recorded_at),CURRENT_TIMESTAMP(6)) FROM igs_slot_custody_qa.copied_open_receipt r JOIN igs_slot_authority_qa.copied_open_receipt m USING(attempt) JOIN igs_slot_custody_qa.weighted_plan a USING(attempt) WHERE a.generation=1');[[ "$old" -gt 120 ]]&&break;sleep 1;done
      test "$old" -gt 120
      phase "$stem-thirdquote" 0;frozen >"$dir/all-three";test "$(wc -l <"$dir/all-three")" = 3;cmp "$dir/first-two" <(head -2 "$dir/all-three");crash
      phase "$stem-thirdsave" 87;observe_current;test "$backup" = "$(awk 'NR==1{print $1}' "$dir/chain-final.sha")"
      paid="$current";crash;phase "$stem-thirdrecord" 88;crash;phase "$stem-thirdend" 0
      test "$(sha256sum "${pair[1]}"|cut -d' ' -f1)" = "$paid";test "$(sha256sum "${pair[0]}"|cut -d' ' -f1)" != "$paid"
      cmp "$dir/all-three" <(frozen)
      test "$("${cli[@]}" -Nse 'SELECT (SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_hold),(SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_receipt),(SELECT COUNT(*) FROM igs_slot_authority_qa.copied_open_receipt),(SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_lineage)')" = "$(printf '3\t3\t3\t2')"
      for n in $(seq -w 1 17);do test "$(cat proofs/"$stem"-*.txt|grep -c "^PASS N RG$n ")" = 1;done
      cat proofs/"$stem"-*.txt;exit 0
   fi
   phase "$stem-last" 88;crash;phase "$stem-final2" 0
   sha256sum -c --status "$dir/chain-final.sha"
   test "$("${cli[@]}" -Nse 'SELECT (SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_hold),(SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_receipt),(SELECT COUNT(*) FROM igs_slot_authority_qa.copied_open_receipt),(SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_lineage)')" = "$(printf '2\t2\t2\t1')"
   for n in $(seq -w 1 19);do test "$(cat proofs/"$stem"-*.txt|grep -c "^PASS N SG$n ")" = 1;done
   cat proofs/"$stem"-*.txt;exit 0
fi
case "${1:-}" in
 --copied-save-item-gold|--copied-save-item-gold-exact|--copied-save-item|--copied-save-virtual|--copied-save-item-nosave|--copied-save-virtual-nosave)
   label=OI;left=2; if [[ "$1" == --copied-save-virtual* ]];then label=OV;left=0;fi
   stem="${1#--}";count_for(){
     local n="$1"
     test "$("${cli[@]}" -Nse "SELECT (SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_hold),(SELECT COUNT(*) FROM igs_slot_custody_qa.copied_open_receipt),(SELECT COUNT(*) FROM igs_slot_authority_qa.copied_open_receipt),(SELECT COALESCE(SUM(quantity),0) FROM igs_slot_custody_qa.virtual_key_balance)")" = "$(printf '1\t%s\t%s\t%s' "$n" "$n" "$left")"
   }
   if [[ "$1" == *-nosave ]];then
      phase "$stem-begin" 89;count_for 0
      mapfile -t stock < <(find "$s" -type f -path '*/playerdata/*.dat*'|LC_ALL=C sort);test "${#stock[@]}" = 1;sha256sum "${stock[@]}" >"$dir/open.sha"
      crash;phase "$stem-restart" 0;count_for 0;sha256sum -c --status "$dir/open.sha"
      for n in 20 21;do grep -q "^PASS N $label$n " "proofs/$stem-restart.txt";done
   else
      phase "$stem-begin" 87;count_for 0
      mapfile -t stock < <(find "$s" -type f -path '*/playerdata/*.dat*'|LC_ALL=C sort);test "${#stock[@]}" = 2;sha256sum "${stock[@]}" >"$dir/open.sha"
      test "${stock[0]}" = "${stock[1]%_old}"
      hash0=$(sha256sum "${stock[0]}"|cut -d' ' -f1);hash1=$(sha256sum "${stock[1]}"|cut -d' ' -f1)
      test "$("${cli[@]}" -Nse "SELECT LOWER(HEX(prior_bytes)) FROM igs_slot_custody_qa.copied_open_hold")" = "$hash1"
      crash;count_for 0;sha256sum -c --status "$dir/open.sha"
      # Use hashes obtained independently from the two ordinary canonical files while the game JVM is dead.
      # This short-lived credential is local to the launcher; neither the recorder nor game authority has this grant.
      witness=("$tools/usr/bin/mariadb" --no-defaults --protocol=tcp -hlocalhost -P"$SLOT_PORT" --ssl-ca="$SLOT_CA" --ssl-verify-server-cert -ustock_witness)
      test "$(MYSQL_PWD="$stock_secret" "${witness[@]}" -Nse "INSERT INTO igs_slot_authority_qa.copied_open_observed(attempt,owner,binding,prior_bytes,after_bytes) SELECT attempt,owner,binding,prior_bytes,UNHEX('$hash0') FROM igs_slot_custody_qa.copied_open_hold WHERE prior_bytes=UNHEX('$hash1'); SELECT ROW_COUNT()")" = 1
      phase "$stem-record" 88;count_for 1
      for schema in igs_slot_custody_qa igs_slot_authority_qa;do
        test "$("${cli[@]}" -Nse "SELECT LOWER(HEX(after_bytes)),LOWER(HEX(prior_bytes)) FROM $schema.copied_open_receipt")" = "$(printf '%s\t%s' "$hash0" "$hash1")"
      done
      crash;phase "$stem-final" 0;count_for 1;sha256sum -c --status "$dir/open.sha"
      for n in $(seq -w 1 19) 22 23;do test "$(cat "proofs/$stem-begin.txt" "proofs/$stem-record.txt" "proofs/$stem-final.txt"|grep -c "^PASS N $label$n ")" = 1;done
   fi
   if [[ "$1" == --copied-save-virtual ]];then
      test "$(grep -c '^PASS N ED14 ' "proofs/$stem-begin.txt")" = 1
   fi
   if [[ "$1" == --copied-save-item-gold* ]];then
      ids=(01 04 05 06 07 08 09 10);cost=3
      if [[ "$1" == *-exact ]];then ids+=(11 13);cost=8;else ids+=(02 03 12);fi
      for n in "${ids[@]}";do test "$(cat "proofs/$stem-begin.txt" "proofs/$stem-final.txt"|grep -c "^PASS N ED$n ")" = 1;done
      test "$("${cli[@]}" -Nse "SELECT CONCAT(material,':',take_n,':',before_n,':',reward_item,':',reward_n) FROM igs_slot_custody_qa.copied_open_hold")" = "minecraft:gold_ingot:$cost:8:minecraft:diamond:4"
   fi
   cmp <(printf '%s\n' "${stock[@]}") <(find "$s" -type f -path '*/playerdata/*.dat*' | LC_ALL=C sort)
   cat proofs/"$stem"-*.txt;exit 0;;
esac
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
