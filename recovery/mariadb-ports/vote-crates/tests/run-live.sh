#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
: "${MARIADB_TOOLS:?Path to extracted signed MariaDB tools (usr/ inside this path)}"
: "${JAVA_HOME:?Path to a JDK 17 or newer}"
: "${MARIADB_CONNECTOR:?Path to the pinned MariaDB Connector/J jar}"
port=${FIXTURE_PORT:-25526}
root=$(mktemp -d)
pid=""
cleanup() {
    if [[ -n $pid ]]; then kill -TERM "$pid" 2>/dev/null || :; wait "$pid" 2>/dev/null || :; fi
    rm -rf -- "$root"
}
trap cleanup EXIT
export LD_LIBRARY_PATH="$MARIADB_TOOLS/usr/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
DB="$MARIADB_TOOLS/usr/sbin/mariadbd"
CLIENT="$MARIADB_TOOLS/usr/bin/mariadb"
SHARE="$MARIADB_TOOLS/usr/share/mariadb"
printf '%s  %s\n' 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$MARIADB_CONNECTOR" | sha256sum -c --status -
"$MARIADB_TOOLS/usr/bin/mariadb-install-db" --no-defaults --basedir="$MARIADB_TOOLS/usr" --datadir="$root/data" \
    --auth-root-authentication-method=normal --skip-test-db --socket= --skip-name-resolve --innodb-use-native-aio=0 >"$root/install.log" 2>&1 || { cat "$root/install.log"; exit 1; }
openssl req -newkey rsa:2048 -nodes -x509 -days 1 -subj /CN=fixture-ca -keyout "$root/ca.key" -out "$root/ca.pem" >/dev/null 2>&1
openssl req -newkey rsa:2048 -nodes -subj /CN=localhost -keyout "$root/server.key" -out "$root/server.csr" >/dev/null 2>&1
echo 'subjectAltName=DNS:localhost' > "$root/server.ext"
openssl x509 -req -days 1 -in "$root/server.csr" -CA "$root/ca.pem" -CAkey "$root/ca.key" -CAcreateserial -extfile "$root/server.ext" -out "$root/server.pem" >/dev/null 2>&1
admin=$(openssl rand -hex 18); keys=$(openssl rand -hex 18); votes=$(openssl rand -hex 18)
{
    printf '%s\n' "CREATE DATABASE keys_prod;" "CREATE DATABASE votes_prod;" "USE keys_prod;"
    cat sql/install-keys.sql
    echo "INSERT INTO crate_realm VALUES(1,'target');"
    echo "INSERT INTO virtual_key_catalog VALUES('normal');"
    echo 'USE votes_prod;'
    cat sql/install-votes.sql
    echo "INSERT INTO vote_scope VALUES(1,'igs');"
    echo "FLUSH PRIVILEGES;"
    echo "CREATE USER 'fixture_admin'@'127.0.0.1' IDENTIFIED BY '$admin' REQUIRE SSL;"
    echo "GRANT ALL ON *.* TO 'fixture_admin'@'127.0.0.1' WITH GRANT OPTION;"
    echo "CREATE USER 'fixture_keys'@'127.0.0.1' IDENTIFIED BY '$keys' REQUIRE SSL;"
    echo "GRANT SELECT,INSERT,UPDATE ON keys_prod.* TO 'fixture_keys'@'127.0.0.1';"
    echo "CREATE USER 'fixture_votes'@'127.0.0.1' IDENTIFIED BY '$votes' REQUIRE SSL;"
    echo "GRANT SELECT,INSERT,UPDATE ON votes_prod.* TO 'fixture_votes'@'127.0.0.1';"
} | "$DB" --no-defaults --bootstrap --basedir="$MARIADB_TOOLS/usr" --datadir="$root/data" --socket= --skip-networking --innodb-use-native-aio=0 > "$root/bootstrap.log" 2>&1 || { grep -E '(ERROR|Unknown collation|syntax|aborting)' "$root/bootstrap.log" | sed -E 's/[a-f0-9]{36}/REDACTED/g'; exit 1; }
start_db() {
"$DB" --no-defaults --basedir="$MARIADB_TOOLS/usr" --datadir="$root/data" --socket= --bind-address=127.0.0.1 \
    --port="$port" --pid-file="$root/db.pid" --skip-name-resolve --innodb-use-native-aio=0 --require-secure-transport=ON \
    --ssl-ca="$root/ca.pem" --ssl-cert="$root/server.pem" --ssl-key="$root/server.key" >"$root/db.log" 2>&1 &
pid=$!
for _ in {1..50}; do
    if MYSQL_PWD="$admin" "$CLIENT" --no-defaults --protocol=tcp --host=localhost --port="$port" --ssl-ca="$root/ca.pem" --ssl-verify-server-cert --user=fixture_admin -Nse 'SELECT 1' >/dev/null 2>&1; then return 0; fi
    if ! kill -0 "$pid" 2>/dev/null; then cat "$root/db.log"; exit 1; fi
    sleep 0.2
done
echo "MariaDB fixture did not become ready" >&2
return 1
}
start_db
mkdir "$root/classes"
"$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -d "$root/classes" src/dev/igs/recovery/*.java tests/dev/igs/recovery/*.java
FIX_KEYS="$keys" FIX_VOTES="$votes" FIX_ADMIN="$admin" "$JAVA_HOME/bin/java" -cp "$root/classes:$MARIADB_CONNECTOR" \
  dev.igs.recovery.LiveChecks "$port" "$root/ca.pem"

phase() {
    FIX_KEYS="$keys" FIX_VOTES="$votes" "$JAVA_HOME/bin/java" -cp "$root/classes:$MARIADB_CONNECTOR" \
        dev.igs.recovery.RestartChecks "$port" "$root/ca.pem" "$1"
}
phase before > "$root/before.log"
grep '^PASS ' "$root/before.log"
delivery=$(tail -n1 "$root/before.log")
kill -KILL "$pid"
wait "$pid" 2>/dev/null || :
pid=""
rm -f -- "$root/db.pid"
sleep 1.1
start_db
phase "$delivery" | grep '^PASS '
echo '28 live checks passed'

# Opt-in socket-level test; requires the separately built pinned upstream adapter.
if [[ ${RUN_GATEWAY_TESTS:-0} == 1 ]]; then
    gateway_port=${FIXTURE_GATEWAY_PORT:-25527}
    token=$(openssl rand -hex 32)
    wrong_token=$(openssl rand -hex 32)
    cat > "$root/gateway.properties" <<EOF
bind.host=127.0.0.1
bind.port=$gateway_port
reward.key=normal
reward.amount=2
database.endpoint=localhost:$port/votes_prod
database.user=fixture_votes
database.password=$votes
database.ca=$root/ca.pem
database.network=igs
provider.site=$token
player.NetPlayer=c74d521e-0d08-450c-a07b-061e5f2463a8,target
EOF
    gc="gateway/build/gateway.jar:gateway/build/nuvotifier-core.jar:gateway/vendor/*"
    "$JAVA_HOME/bin/java" -cp "$gc" dev.igs.recovery.gateway.GatewayMain "$root/gateway.properties" > "$root/gateway.log" 2>&1 &
    gpid=$!
    trap 'kill -TERM "$gpid" 2>/dev/null || :; wait "$gpid" 2>/dev/null || :; cleanup' EXIT
    for _ in {1..80}; do
        if grep -q 'Vote gateway ready' "$root/gateway.log"; then break; fi
        if ! kill -0 "$gpid" 2>/dev/null; then cat "$root/gateway.log"; exit 1; fi
        sleep 0.15
    done
    "$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -cp "$gc:$root/classes" -d "$root/classes" $(find gateway/test -name '*.java' -type f)
    FIX_TOKEN="$token" FIX_OTHER_TOKEN="$wrong_token" FIX_KEYS="$keys" FIX_VOTES="$votes" FIX_ADMIN="$admin" \
        "$JAVA_HOME/bin/java" -cp "$gc:$root/classes" dev.igs.recovery.GatewayChecks "$port" "$gateway_port" "$root/ca.pem"
fi
if [[ ${RUN_BRIDGE_TESTS:-0} == 1 ]]; then source bridge/run-live-addendum.sh; fi
if [[ ${RUN_FABRIC_AWARD_TESTS:-0} == 1 ]]; then
    [[ ${RUN_BRIDGE_TESTS:-0} == 1 ]]
    source native-fabric/run-award-addendum.sh
fi
if [[ ${RUN_BRIDGE_CLI_TESTS:-0} == 1 ]]; then
    [[ ${RUN_BRIDGE_TESTS:-0} == 1 ]]
    source bridge/run-cli-addendum.sh
fi
if [[ ${RUN_OPEN_RESERVATION_TESTS:-0} == 1 ]]; then source native-crates/run-sql-addendum.sh; fi
