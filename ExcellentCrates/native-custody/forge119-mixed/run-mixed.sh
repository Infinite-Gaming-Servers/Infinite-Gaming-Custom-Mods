#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
root=$PWD
source vendor-cp.sh
test "${OUTSIDE_NET_NS:?outside network namespace}" != "$(readlink /proc/self/ns/net)"
python3 loopback.py
vendor_db=$(realpath "${F119_MARIA:?verified official MariaDB tools}")
export LD_LIBRARY_PATH="$vendor_db/usr/lib/x86_64-linux-gnu"
db="$vendor_db/usr/sbin/mariadbd"
printf '%s  %s\n' 23d1d333be984acd6991140c77dddb47b0cca4ab0bdc5f802612b992d15101b5 "$db" |sha256sum -c --status -
test "$(git hash-object tests/dev/igs/recovery/Maria.java)" = be32453ffc86eac5b1fe12153ea05d0221cce8b3
test "$(git hash-object sql/baseline-install-keys.sql)" = 8a9a810524b33a5de8e4c0df2e4d6b884fba026d
test "$(git hash-object sql/baseline-virtual-open-lab.sql)" = 4d8a057d5fc5952f8976471ed1760b6068545562
d=$(mktemp -d "$root/build/mixed.XXXXXXXX")
dbpid=''
owned(){
 [[ -n "$dbpid" && -f "$d/maria.pid" && "$(cat "$d/maria.pid")" == "$dbpid" &&
     "$(readlink -f "/proc/$dbpid/exe")" == "$(readlink -f "$db")" ]] &&
 tr '\0' '\n' <"/proc/$dbpid/cmdline"|grep -Fxq -- "--datadir=$d/data"
}
cleanup(){
 if owned;then kill -TERM "$dbpid" 2>/dev/null || :;wait "$dbpid" 2>/dev/null || :;fi
 if [[ -z "$dbpid" ]] || ! kill -0 "$dbpid" 2>/dev/null;then rm -rf -- "$d";fi
}
trap cleanup EXIT
user=()
if [[ "$(id -u)" == 0 ]]; then
 awk '$1==0 && $2!=0 && $3==1 { ok++ } END{exit ok!=1}' /proc/self/uid_map
 user=(--user=root)
fi
mkdir -p "$d/playerdata" "$d/stale/playerdata" "$d/generations"
"$vendor_db/usr/bin/mariadb-install-db" --no-defaults "${user[@]}" --basedir="$vendor_db/usr" --datadir="$d/data" \
    --auth-root-authentication-method=normal --skip-test-db --socket= --skip-name-resolve --innodb-use-native-aio=0 >"$d/init.log" 2>&1 ||
    { tail -30 "$d/init.log";exit 1; }
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost -addext subjectAltName=DNS:localhost \
    -keyout "$d/key.pem" -out "$d/ca.pem" >/dev/null 2>&1
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost -addext subjectAltName=DNS:localhost \
    -keyout "$d/wrong-key.pem" -out "$d/wrong-ca.pem" >/dev/null 2>&1
export F119_CA="$d/ca.pem" F119_WRONG_CA="$d/wrong-ca.pem"
export F119_PORT="$(python3 -c 'import socket;s=socket.socket();s.bind(("127.0.0.1",0));print(s.getsockname()[1]);s.close()')"
export F119_DBA="$(openssl rand -hex 24)" F119_AUTH="$(openssl rand -hex 24)" F119_RECORD="$(openssl rand -hex 24)" F119_READ="$(openssl rand -hex 24)"
cli=("$vendor_db/usr/bin/mariadb" --no-defaults --protocol=tcp -hlocalhost -P"$F119_PORT" --ssl-ca="$F119_CA" --ssl-verify-server-cert -uroot)
start(){
 "$db" --no-defaults "${user[@]}" --basedir="$vendor_db/usr" --datadir="$d/data" --socket= --port="$F119_PORT" --bind-address=127.0.0.1 \
       --pid-file="$d/maria.pid" --ssl-cert="$F119_CA" --ssl-key="$d/key.pem" --ssl-ca="$F119_CA" --innodb-flush-log-at-trx-commit=1 \
       --require-secure-transport=ON --skip-name-resolve --innodb-use-native-aio=0 >>"$d/db.log" 2>&1 &
 dbpid=$!
 for _ in {1..100}; do
    if owned && "${cli[@]}" -e 'SELECT 1' >/dev/null 2>&1;then return 0;fi
    kill -0 "$dbpid" 2>/dev/null || { tail -25 "$d/db.log";return 1; }
    sleep 0.1
 done
 return 1
}
crash(){
 owned
 kill -KILL "$dbpid";local st=0;wait "$dbpid" 2>/dev/null || st=$?
 test "$st" -eq 137
 dbpid='';rm -f -- "$d/maria.pid"
 start
}
start
"${cli[@]}" <sql/slot-proof.sql >"$d/schema.log" 2>&1 || { tail -25 "$d/schema.log";exit 1; }
"${cli[@]}" <sql/mixed-custody.sql >"$d/mixed-schema.log" 2>&1 || { tail -25 "$d/mixed-schema.log";exit 1; }
export F119_ISSUER="$(openssl rand -hex 24)"
{
 for row in "slot_admin:$F119_DBA" "slot_authority:$F119_AUTH" "slot_recorder:$F119_RECORD" "slot_witness:$F119_READ" "key_issuer:$F119_ISSUER";do
  printf "CREATE USER '%s'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\n" "${row%%:*}" "${row#*:}"
 done
 echo "GRANT ALL ON igs_slot_custody_qa.* TO 'slot_admin'@'127.0.0.1'; GRANT ALL ON igs_slot_authority_qa.* TO 'slot_admin'@'127.0.0.1';"
 for lane in slot_authority slot_recorder slot_witness; do
  printf "GRANT SELECT ON igs_slot_custody_qa.* TO '%s'@'127.0.0.1'; GRANT SELECT ON igs_slot_authority_qa.* TO '%s'@'127.0.0.1';\n" "$lane" "$lane"
 done
 echo "GRANT SELECT,INSERT ON igs_slot_authority_qa.mixed_issuer TO 'key_issuer'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.mixed_admit TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.mixed_observed TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT,UPDATE ON igs_slot_authority_qa.weight_catalog TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.weight_identity TO 'slot_authority'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_custody_qa.weighted_plan TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_custody_qa.mixed_intent TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_custody_qa.mixed_receipt TO 'slot_recorder'@'127.0.0.1';"
 echo "GRANT INSERT ON igs_slot_authority_qa.mixed_receipt TO 'slot_recorder'@'127.0.0.1';"
} |"${cli[@]}" >/dev/null
export F119_REC="$F119_RECORD"
printf 'MariaDB fixture server %s over verified TLS\n' "$("${cli[@]}" -Nse 'SELECT VERSION()')" >logs/mixed-version.txt
phase(){
  local name="$1"
  timeout 85 "$j17/bin/java" -Xmx660m -XX:ActiveProcessorCount=3 -Dlog4j2.disableJmx=true -Djava.net.preferIPv4Stack=true \
      -Digs.crates.native-timer.private-qa=true -cp "build/witness-test.jar:build/witness-a.jar:$vanilla:$extra:$universal:$driver$cp" \
      dev.igs.crates.forgewitness.NativeMixedProof "$name" "$d" >"$d/$name.log" 2>&1 ||
      { sed -n '/PASS /p; /Exception/,$p' "$d/$name.log"|tail -60;return 1; }
  grep -E 'PASS [MXP][0-9]+ ' "$d/$name.log"|sed -E 's/.*(PASS [MXP][0-9]+ )/\1/'|sed -E 's/\x1b\[[0-9;]*m//g' >"logs/mixed-$name-results.txt"
}
phase before
find "$d/playerdata" "$d/generations" "$d/stale/playerdata" -type f -print0 | LC_ALL=C sort -z | xargs -0 sha256sum >"$d/file-before.hash"
crash
printf 'PASS Y01 isolated bounded mixed MariaDB SIGKILL 137 after the free terminal and before the item-cost terminal; same persistent storage restarted\n' >logs/mixed-restart-results.txt
phase resume
crash
printf 'PASS Y02 second isolated bounded mixed MariaDB SIGKILL 137 after second exact terminal; same persistent storage restarted\n' >>logs/mixed-restart-results.txt
phase verify
sha256sum --check --status "$d/file-before.hash"
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.mixed_receipt a JOIN igs_slot_authority_qa.mixed_receipt b USING(attempt,binding,primary_bytes,backup_bytes,finished,daily_until)')" = 2
test "$("${cli[@]}" -Nse 'SELECT COUNT(*) FROM igs_slot_custody_qa.vote_key_receipt')" = 0
printf 'PASS Y03 exact primary/old and fixture generations unchanged, two same receipts and no votes after both restarts\n' >>logs/mixed-restart-results.txt
for group in before resume verify restart;do cat "logs/mixed-$group-results.txt";done
