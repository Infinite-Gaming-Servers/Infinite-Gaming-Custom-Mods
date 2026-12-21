#!/bin/sh
# Disposable signed MariaDB lab only. Never point this script at an existing daemon/data directory.
set -eu
umask 077
cd "$(dirname "$0")"
: "${MARIADB_TOOLCHAIN:?Verified unpacked Debian MariaDB packages}"
: "${MARIADB_CONNECTOR_JAR:?Verified MariaDB Connector/J}"
export MARIADB_CONNECTOR_JAR
p="$(mktemp -d)"
port="${SK_FIXTURE_PORT:-25527}"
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
    cat schema.sql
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
if [ "${1:-}" = "--minecraft" ]; then
    shift
    test "$#" -gt 0
    export SK_NATIVE_SQL_FIXTURE=1
    "$@"
    test "$(query -e 'SELECT COUNT(*),SUM(delta) FROM skillwork_receipt')" = "$(printf '5\t965')"
    test "$(query -e 'SELECT COUNT(*),SUM(xp) FROM skillwork_xp')" = "$(printf '5\t965')"
    test "$(query -e 'SELECT DISTINCT LOWER(HEX(player)) FROM skillwork_xp')" = 'b30c4e86605548d48ee829368a3d1bfd'
    file=$(find build-native-proof/disposable-gametest -path '*/playerdata/b30c4e86-6055-48d4-8ee8-29368a3d1bfd.dat' -type f | head -1)
    test -n "$file"
    gzip -t "$file"
    test ! -e build-native-proof/disposable-gametest/eula.txt
    test "$(query -e 'SELECT GROUP_CONCAT(xp ORDER BY skill) FROM skillwork_xp')" = '400,105,60,100,300'
    printf '%s\n' 'PASS independent SQL has five exact preconfigured XP amounts for the same saved Survival fixture UUID; NBT gzip valid; no EULA file'
else
    sh verify.sh --fixture
    test "$(query -e 'SELECT COUNT(*),SUM(delta) FROM skillwork_receipt')" = "$(printf '2\t13')"
    test "$(query -e 'SELECT SUM(xp) FROM skillwork_xp')" = "13"
    printf '%s\n' 'PASS independent SQL observed exactly two receipts and 13 XP'
fi
