#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Disposable signed MariaDB lab only. Never point this script at an existing daemon/data directory.
set -eu
umask 077
cd "$(dirname "$0")/.."
: "${MARIADB_TOOLCHAIN:?Verified unpacked Debian MariaDB packages}"
p="$(mktemp -d)"
port="${SK_FIXTURE_PORT:-$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')}"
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
    cat ../../NeoForge/1.21.1/schema.sql
    printf "INSERT INTO skillwork_world VALUES(UNHEX(REPLACE('%s','-','')),0);\n" "$SK_FIXTURE_WORLD"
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
test -f build/skillwork-forge.jar
mkdir "$p/test"
unzip -p build/skillwork-forge.jar META-INF/jarjar/mariadb-java-client-3.5.11.jar > "$p/ownjdbc.jar"
test "$(sha256sum "$p/ownjdbc.jar"|cut -d' ' -f1)" = 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4
"${JAVA21_HOME:?}/bin/javac" --release 17 -proc:none -cp build/skillwork-forge.jar -d "$p/test" src/test/java/igs/skillwork/ForgeLedgerChecks.java src/test/java/igs/skillwork/ForgeOreLedgerChecks.java
run(){
 "${JAVA17_HOME:?}/bin/java" -XX:ActiveProcessorCount=2 -Xmx128m -cp "$p/test:build/skillwork-forge.jar:$p/ownjdbc.jar" igs.skillwork.ForgeOreLedgerChecks "$1"
}
finger(){
 query -e 'SELECT HEX(world),HEX(event),HEX(player),skill,delta,applied_revision FROM skillwork_receipt ORDER BY event; SELECT HEX(world),HEX(player),skill,xp FROM skillwork_xp ORDER BY world,player,skill; SELECT HEX(world),revision FROM skillwork_world ORDER BY world'
}
run first
finger >"$p/before"
kill -KILL "$pid"; wait "$pid" || :; unset pid
"$sbin" --no-defaults --basedir="$base" --datadir="$p/data" --socket='' \
    --bind-address=127.0.0.1 --port="$port" --skip-name-resolve --ssl-ca="$p/ca.pem" \
    --ssl-cert="$p/server.pem" --ssl-key="$p/server.key" --require-secure-transport=ON \
    --innodb-flush-log-at-trx-commit=1 --log-error="$p/restarted.log" >"$p/restarted.stderr" 2>&1 &
pid=$!
for i in $(seq 1 30); do
  if query -e 'SELECT 1' >/dev/null 2>&1;then break;fi;kill -0 "$pid";sleep 1
done
run after
finger >"$p/after"; cmp "$p/before" "$p/after"
test "$(query -e 'SELECT COUNT(*),COUNT(DISTINCT event),SUM(delta),COUNT(DISTINCT player) FROM skillwork_receipt')" = "$(printf '19\t19\t29527\t1')"
test "$(query -e 'SELECT GROUP_CONCAT(delta ORDER BY delta) FROM skillwork_receipt')" = '300,400,500,600,700,750,800,900,900,1000,1300,1300,1300,1400,1700,1900,2400,3600,7777'
test "$(query -e 'SELECT COUNT(*),SUM(xp) FROM skillwork_xp')" = "$(printf '1\t29527')"
test "$(query -e 'SELECT revision FROM skillwork_world')" = 19
echo 'PASS F120-ORE-SQL independent SQL read: all receipt/owner/skill/position/revision rows unchanged across real daemon restart and replays'
