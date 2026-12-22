#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Disposable signed MariaDB lab only. Never point this script at an existing daemon/data directory.
set -eu
umask 077
cd "$(dirname "$0")/.."
case "${1:-}" in --dig) mode=dig; build=build-dig-test; flag=-PdigGameTest;; --ores) mode=ores; build=build-ores-test; flag=-PoreGameTest;; --gold) mode=gold; build=build-timber-test; flag=-PtimberGameTest; export SK_NATIVE_GOLD_FIXTURE=1;; --giga) mode=giga; build=build-giga-test; flag=-PgigaGameTest;; "") mode=ordinary; build=build-excavation-test; flag=-PexcavationGameTest;; *) echo 'Usage: verify-dirt-ledger.sh [--giga|--gold|--ores|--dig]' >&2; exit 2;; esac
test ! -e "$build"/disposable-world/world && test ! -e "$build"/disposable-reopen/world || { echo 'Refusing previously used test worlds' >&2; exit 2; }
test ! -e "$build"/disposable-world/eula.txt && test ! -e "$build"/disposable-reopen/eula.txt
for dir in "$build"/disposable-world "$build"/disposable-reopen; do
    mkdir -p "$dir"
    test ! -e "$dir/server.properties" || { echo 'Refusing existing server configuration' >&2; exit 2; }
    printf '%s\n' 'server-ip=127.0.0.1' 'server-port=0' 'online-mode=true' 'spawn-protection=0' > "$dir/server.properties"
done
: "${MARIADB_TOOLCHAIN:?Verified unpacked Debian MariaDB packages}"
g="${GRADLE:-gradle}"
command -v "$g" >/dev/null || { echo 'Gradle executable required' >&2; exit 2; }
p="$(mktemp -d)"
port="${SK_FIXTURE_PORT:-$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')}";
case "$port" in ''|*[!0-9]*) exit 2;; esac
export SK_FIXTURE_PORT="$port"
cleanup() {
    if [ -n "${pid:-}" ]; then kill "$pid" 2>/dev/null || :; wait "$pid" 2>/dev/null || :; fi
    rm -rf "$p"
}
trap cleanup EXIT HUP INT TERM
base="$MARIADB_TOOLCHAIN/usr"
export LD_LIBRARY_PATH="$base/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
sbin="$base/sbin/mariadbd"
bin="$base/bin/mariadb"
unset MYSQL_PWD
export SK_FIXTURE_SCHEMA=skillwork_fixture_ledger SK_FIXTURE_USER=skillwork_fixture
export SK_FIXTURE_WORLD=1ab1db02-1345-4e40-80e0-12b913e28a78
export SK_FIXTURE_CA="$p/ca.pem"
export SK_FIXTURE_ORE_SITES="$p/ore-sites.tsv"
export SK_FIXTURE_PASSWORD="$(openssl rand -hex 20)"
openssl req -x509 -newkey rsa:2048 -nodes -subj /CN=skillwork-fixture-ca \
    -days 1 -keyout "$p/ca.key" -out "$p/ca.pem" >"$p/ssl.log" 2>&1
openssl req -new -newkey rsa:2048 -nodes -subj /CN=localhost \
    -keyout "$p/server.key" -out "$p/server.csr" >>"$p/ssl.log" 2>&1
printf 'subjectAltName=DNS:localhost,IP:127.0.0.1\nextendedKeyUsage=serverAuth\n' > "$p/cert.ext"
openssl x509 -req -in "$p/server.csr" -CA "$p/ca.pem" -CAkey "$p/ca.key" \
    -CAcreateserial -days 1 -extfile "$p/cert.ext" -out "$p/server.pem" >>"$p/ssl.log" 2>&1
"$base/bin/mariadb-install-db" --no-defaults --basedir="$base" --skip-test-db \
    --auth-root-authentication-method=normal --datadir="$p/data" --socket='' >"$p/init.log" 2>&1
{
    printf "CREATE DATABASE %s;\nUSE %s;\n" "$SK_FIXTURE_SCHEMA" "$SK_FIXTURE_SCHEMA"
    cat schema.sql
    printf "INSERT INTO skillwork_world VALUES(UNHEX(REPLACE('%s','-','')),0);\n" "$SK_FIXTURE_WORLD"
    if [ "$mode" = giga ]; then
        cat giga-schema.sql
        printf "INSERT INTO skillwork_xp SELECT world,UNHEX(LPAD(HEX(61),32,'0')),3,201000 FROM skillwork_world;\n"
        printf "INSERT INTO skillwork_xp SELECT world,UNHEX(LPAD(HEX(62),32,'0')),3,200960 FROM skillwork_world;\n"
        printf "INSERT INTO skillwork_xp SELECT world,UNHEX(LPAD(HEX(63),32,'0')),3,201000 FROM skillwork_world;\n"
    elif [ "$mode" != gold ] && [ "$mode" != ores ] && [ "$mode" != dig ]; then
    printf "INSERT INTO skillwork_xp SELECT world,UNHEX(LPAD(HEX(61),32,'0')),3,200960 FROM skillwork_world;\n"
    printf "INSERT INTO skillwork_xp SELECT world,UNHEX(LPAD(HEX(62),32,'0')),3,201000 FROM skillwork_world;\n"
    printf "INSERT INTO skillwork_xp SELECT world,UNHEX(LPAD(HEX(64),32,'0')),3,11010000 FROM skillwork_world;\n"
    fi
    printf "CREATE USER '%s'@'127.0.0.1' IDENTIFIED BY '%s' REQUIRE SSL;\n" "$SK_FIXTURE_USER" "$SK_FIXTURE_PASSWORD"
    printf "GRANT SELECT,INSERT,UPDATE ON %s.* TO '%s'@'127.0.0.1';\n" "$SK_FIXTURE_SCHEMA" "$SK_FIXTURE_USER"
    # Bootstrap root is only temporary and no DBA route is required after this startup script.
    printf "ALTER USER 'root'@'localhost' ACCOUNT LOCK;\n"
} >"$p/init.sql"
"$sbin" --no-defaults --basedir="$base" --datadir="$p/data" --socket='' \
    --bind-address=127.0.0.1 --port="$port" --skip-name-resolve --init-file="$p/init.sql" \
    --ssl-ca="$p/ca.pem" --ssl-cert="$p/server.pem" --ssl-key="$p/server.key" --require-secure-transport=ON \
    --innodb-flush-log-at-trx-commit=1 --log-error="$p/server.log" >"$p/server.stderr" 2>&1 &
pid=$!
printf '[client]\nuser=%s\npassword=%s\n' "$SK_FIXTURE_USER" "$SK_FIXTURE_PASSWORD" >"$p/client.cnf"
query() {
    "$bin" --defaults-file="$p/client.cnf" --protocol=TCP --host=localhost --port="$port" \
        --ssl-ca="$p/ca.pem" --ssl-verify-server-cert --connect-timeout=2 "$SK_FIXTURE_SCHEMA" --batch --skip-column-names "$@"
}
for i in $(seq 1 30); do
    if query -e 'SELECT 1' >/dev/null 2>&1; then break; fi
    kill -0 "$pid"; sleep 1
done
query -e 'SELECT VERSION()'


replay(){ "$g" "$flag" "$@" runGameTestServer; }
replay
finger(){ query -e 'SELECT HEX(world),revision FROM skillwork_world;SELECT HEX(event),HEX(player),skill,delta FROM skillwork_receipt ORDER BY event;SELECT HEX(player),skill,xp FROM skillwork_xp ORDER BY player;'|sha256sum|cut -d" " -f1; }
epoch(){ query -e 'SELECT HEX(world),HEX(owner),HEX(epoch),started,active_until,cooldown_until FROM skillwork_giga_dirt ORDER BY world,owner;' | sha256sum | cut -d" " -f1; }
if [ "$mode" = dig ]; then
    python3 tests/verify-dig-receipts.py "$SK_FIXTURE_ORE_SITES" > "$p/dig-expected"
    query -e 'SELECT HEX(event),HEX(player),skill,delta FROM skillwork_receipt ORDER BY event' >"$p/dig-actual"
    cmp "$p/dig-expected" "$p/dig-actual"
    test "$(query -e 'SELECT COUNT(*),MIN(skill),MAX(skill),SUM(xp) FROM skillwork_xp')" = "$(printf '1\t3\t3\t730')"
    test "$(query -e 'SELECT revision FROM skillwork_world')" = 16
    echo 'PASS DIG-SQL exact 16 generated site IDs, original owner and every pinned payout; only Excavation'
elif [ "$mode" = ores ]; then
    test "$(query -e 'SELECT COUNT(*),COUNT(DISTINCT event),MIN(skill),MAX(skill),COUNT(DISTINCT player) FROM skillwork_receipt')" = "$(printf '19\t19\t1\t1\t1')"
    test "$(query -e 'SELECT GROUP_CONCAT(delta ORDER BY delta) FROM skillwork_receipt')" = '300,400,500,600,700,750,800,900,900,1000,1300,1300,1300,1400,1700,1900,2400,3600,7777'
    test "$(query -e 'SELECT COUNT(*),MIN(xp) FROM skillwork_xp')" = "$(printf '1\t29527')"
    test "$(query -e 'SELECT revision FROM skillwork_world')" = 19
    echo 'PASS ORE-SQL exact pinned distribution, nineteen distinct Mining receipts, one owner and no other skills'
elif [ "$mode" = gold ]; then
    test "$(query -e 'SELECT COUNT(*),SUM(delta),COUNT(DISTINCT event),MIN(skill),MAX(skill),COUNT(DISTINCT player) FROM skillwork_receipt')" = "$(printf '6\t9600\t6\t1\t1\t1')"
    test "$(query -e 'SELECT GROUP_CONCAT(n ORDER BY delta) FROM (SELECT delta,COUNT(*) n FROM skillwork_receipt GROUP BY delta) a')" = '3,3'
    test "$(query -e 'SELECT COUNT(*),MIN(xp),MAX(xp) FROM skillwork_xp')" = "$(printf '1\t9600\t9600')"
    test "$(query -e 'SELECT revision FROM skillwork_world')" = 6
    echo 'PASS GOLD-SQL six distinct original owner receipts, three of each ore payout, Mining only, no guest or other skill, revision six'
elif [ "$mode" = giga ]; then
    test "$(query -e 'SELECT COUNT(*),SUM(delta),COUNT(DISTINCT event) FROM skillwork_receipt')" = "$(printf '12\t750\t12')"
    test "$(query -e 'SELECT revision FROM skillwork_world')" = 12
    test "$(query -e 'SELECT GROUP_CONCAT(xp ORDER BY player) FROM skillwork_xp WHERE skill=3')" = '201510,201160,201040'
    test "$(query -e 'SELECT COUNT(*),MIN(active_until-started),MIN(cooldown_until-active_until) FROM skillwork_giga_dirt WHERE owner=UNHEX(LPAD(HEX(61),32,"0"))')" = "$(printf '1\t4000\t240000')"
    test "$(query -e 'SELECT COUNT(*) FROM skillwork_giga_dirt')" = 2
    test "$(query -e 'SELECT GROUP_CONCAT(n ORDER BY delta) FROM (SELECT delta,COUNT(*) n FROM skillwork_receipt GROUP BY delta) r')" = '6,3,3'
    original_epoch=$(epoch);echo 'PASS GIGA-SQL exactly 6 normal, 3 distinct treasure and 3 boosted receipts; two activated owners; 4-second owner activation and 240-second cooldown'
else
test "$(query -e 'SELECT COUNT(*),SUM(delta),COUNT(DISTINCT event) FROM skillwork_receipt')" = "$(printf '19\t14280\t19')"
test "$(query -e 'SELECT revision FROM skillwork_world')" = 19
test "$(query -e "SELECT GROUP_CONCAT(xp ORDER BY player) FROM skillwork_xp WHERE skill=3")" = '201130,201040,40,11024030'
echo 'PASS SQL independent 19 distinct Excavation receipts; 14280 new XP; revision 19'
fi
before=$(finger)
kill -KILL "$pid"; wait "$pid" || :; unset pid
"$sbin" --no-defaults --basedir="$base" --datadir="$p/data" --socket='' --bind-address=127.0.0.1 --port="$port" --skip-name-resolve --ssl-ca="$p/ca.pem" --ssl-cert="$p/server.pem" --ssl-key="$p/server.key" --require-secure-transport=ON --innodb-flush-log-at-trx-commit=1 --log-error="$p/reopened.log" >"$p/reopened.stderr" 2>&1 &
pid=$!
for i in $(seq 1 30);do if query -e 'SELECT 1' >/dev/null 2>&1;then break;fi;kill -0 "$pid";sleep 1;done
test "$before" = "$(finger)";echo 'PASS SQL baseline exactly recovered after actual MariaDB crash'
if [ "$mode" = giga ];then test "$original_epoch" = "$(epoch)";echo 'PASS GIGA-SQL original epoch and exact millisecond times survive the killed daemon';fi
if [ "$mode" = dig ]; then
    SK_FIXTURE_OLD_DIG=1; export SK_FIXTURE_OLD_DIG; replay; unset SK_FIXTURE_OLD_DIG
    test "$before" = "$(finger)";echo 'PASS DIG-SQL untouched reserve in original reloaded world grants no XP'
fi
export SK_FIXTURE_REOPEN=1
replay -PexcavationReplay
if [ "$mode" = dig ]; then
    test "$before" = "$(finger)"
    echo 'PASS DIG-SQL original generated coordinates harvested again after database crash: zero new XP or receipts'
elif [ "$mode" = ores ]; then
    test "$before" = "$(finger)";echo 'PASS ORE-SQL all original native coordinates replayed against the same durable ledger with no new row or XP'
elif [ "$mode" = gold ]; then
    test "$before" = "$(finger)";echo 'PASS GOLD-SQL both native profile reads after restart leave all six durable receipts and XP unchanged'
elif [ "$mode" = giga ]; then
    test "$(query -e 'SELECT COUNT(*),SUM(delta),COUNT(DISTINCT event) FROM skillwork_receipt')" = "$(printf '13\t790\t13')"
    test "$(query -e 'SELECT revision FROM skillwork_world')" = 13
    test "$(query -e 'SELECT GROUP_CONCAT(xp ORDER BY player) FROM skillwork_xp WHERE skill=3')" = '201550,201160,201040'
    test "$original_epoch" = "$(epoch)"
    echo 'PASS GIGA-SQL original epoch untouched; only one new ordinary receipt after native restart'
else
    test "$before" = "$(finger)";echo 'PASS SQL two genuine new native harvests of replayed sites did not alter any balance, receipt, or revision'
fi
test ! -e "$build"/disposable-reopen/eula.txt;test ! -e "$build"/disposable-world/eula.txt
