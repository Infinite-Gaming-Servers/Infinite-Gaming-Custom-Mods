#!/usr/bin/env bash
set -euo pipefail
umask 077
# SPDX-License-Identifier: GPL-3.0-only
# Self-contained, disposable Linux development fixture. No access to any existing DB or world.
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?JDK 21}" "${MARIADB_TOOLS:?signed MariaDB 11.8.9 tool root with usr/}" "${MARIADB_CONNECTOR:?pinned MariaDB Connector/J 3.5.11}"
if [[ "${1:-}" != --isolated ]]; then
    export ORIGINAL_NET_NS=$(readlink /proc/self/ns/net)
    exec unshare --user --map-root-user --net bash tests/test-legacy-keys.sh --isolated
fi
[[ "$(readlink /proc/self/ns/net)" != "${ORIGINAL_NET_NS:?}" ]]
python3 - <<'PYLO'
import fcntl, pathlib, socket, struct
interfaces={s.split(":")[0].strip() for s in pathlib.Path("/proc/net/dev").read_text().splitlines() if ":" in s}
if interfaces != {"lo"}: raise SystemExit("Isolated loopback namespace required")
with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as s:
    req=struct.pack("16sH22x",b"lo",0)
    flags=struct.unpack("16sH22x",fcntl.ioctl(s.fileno(),0x8913,req))[1]
    fcntl.ioctl(s.fileno(),0x8914,struct.pack("16sH22x",b"lo",flags|1))
PYLO
labuser=()
if [[ "$(id -u)" == 0 ]]; then
    awk '$1==0 && $2!=0 && $3==1 { valid++ } END{exit valid!=1}' /proc/self/uid_map
    labuser=(--user=root)
fi
port=25526
root=$(mktemp -d /tmp/igs-vote-key-contract.XXXXXXXXX)
pid=""
cleanup() {
    if [[ -n $pid ]]; then kill -TERM "$pid" 2>/dev/null || :; wait "$pid" 2>/dev/null || :; fi
    [[ "$root" == /tmp/igs-vote-key-contract.* ]] && rm -rf -- "$root"
}
trap cleanup EXIT
export LD_LIBRARY_PATH="$MARIADB_TOOLS/usr/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
DB="$MARIADB_TOOLS/usr/sbin/mariadbd"
CLIENT="$MARIADB_TOOLS/usr/bin/mariadb"
printf '%s  %s\n' 23d1d333be984acd6991140c77dddb47b0cca4ab0bdc5f802612b992d15101b5 "$DB" | sha256sum -c --status -
printf '%s  %s\n' 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$MARIADB_CONNECTOR" | sha256sum -c --status -
"$MARIADB_TOOLS/usr/bin/mariadb-install-db" --no-defaults "${labuser[@]}" --basedir="$MARIADB_TOOLS/usr" --datadir="$root/data" \
    --auth-root-authentication-method=socket --skip-test-db --socket= --skip-name-resolve --innodb-use-native-aio=0 >"$root/install.log" 2>&1 || { cat "$root/install.log"; exit 1; }
openssl req -newkey rsa:2048 -nodes -x509 -days 1 -subj /CN=fixture-ca -keyout "$root/ca.key" -out "$root/ca.pem" >/dev/null 2>&1
openssl req -newkey rsa:2048 -nodes -subj /CN=localhost -keyout "$root/server.key" -out "$root/server.csr" >/dev/null 2>&1
echo 'subjectAltName=DNS:localhost' > "$root/server.ext"
openssl x509 -req -days 1 -in "$root/server.csr" -CA "$root/ca.pem" -CAkey "$root/ca.key" -CAcreateserial -extfile "$root/server.ext" -out "$root/server.pem" >/dev/null 2>&1
admin=$(openssl rand -hex 18); keys=$(openssl rand -hex 18); votes=$(openssl rand -hex 18); health=$(openssl rand -hex 18); upgrade=$(openssl rand -hex 18)
if [[ ${CHECK_OPERATOR_KIT:-0} == 1 ]]; then
    kit_gateway=$(openssl rand -hex 19); kit_bridge=$(openssl rand -hex 19); kit_realm=$(openssl rand -hex 19); kit_health=$(openssl rand -hex 19)
fi
{
    printf '%s\n' "CREATE DATABASE keys_fixture;" "CREATE DATABASE votes_fixture;" "USE keys_fixture;"
    if [[ ${CHECK_KEY_HOLDS:-0} == 1 ]]; then
        sed '/^CREATE TABLE vote_missing_key_fence (/,$d' gateway/work/sql/install-keys.sql
        cat gateway/work/sql/upgrade-realm-key-fence.sql
    elif [[ ${CHECK_OPERATOR_KIT:-0} == 1 ]]; then
        cat tests/prior-voting-schema/install-keys.sql gateway/work/sql/upgrade-realm-key-fence.sql
    else
        cat gateway/work/sql/install-keys.sql
    fi
    echo "INSERT INTO crate_realm VALUES(1,'target');"
    echo "INSERT INTO virtual_key_catalog VALUES('normal');"
    echo 'USE votes_fixture;'
    if [[ ${CHECK_KEY_HOLDS:-0} == 1 ]]; then
        sed '/^CREATE TABLE vote_key_hold (/,$d' gateway/work/sql/install-votes.sql
        echo "INSERT INTO vote_delivery(id,service,account,voted_at_ms,player,destination,key_id,quantity) VALUES(UNHEX(REPLACE(UUID(),'-','')),'fixture','pre_upgrade',1,UNHEX(REPLACE(UUID(),'-','')),'target','normal',1);"
        cat gateway/work/sql/upgrade-key-holds.sql
    elif [[ ${CHECK_OPERATOR_KIT:-0} == 1 ]]; then
        cat tests/prior-voting-schema/install-votes.sql gateway/work/sql/upgrade-key-holds.sql
    else
        cat gateway/work/sql/install-votes.sql
    fi
    echo "INSERT INTO vote_scope VALUES(1,'igs');"
    echo "FLUSH PRIVILEGES;"
    echo "CREATE USER 'fixture_admin'@'127.0.0.1' IDENTIFIED BY '$admin' REQUIRE SSL;"
    echo "GRANT SELECT,INSERT ON keys_fixture.* TO 'fixture_admin'@'127.0.0.1';"
    echo "GRANT SELECT,INSERT ON votes_fixture.* TO 'fixture_admin'@'127.0.0.1';"
    echo "CREATE USER 'fixture_keys'@'127.0.0.1' IDENTIFIED BY '$keys' REQUIRE SSL;"
    echo "GRANT SELECT ON keys_fixture.* TO 'fixture_keys'@'127.0.0.1';"
    echo "GRANT INSERT ON keys_fixture.virtual_key_balance TO 'fixture_keys'@'127.0.0.1';"
    echo "GRANT INSERT(delivery_id,player,key_id,quantity) ON keys_fixture.vote_missing_key_fence TO 'fixture_keys'@'127.0.0.1';"
    echo "GRANT INSERT ON keys_fixture.vote_key_receipt TO 'fixture_keys'@'127.0.0.1';"
    echo "GRANT UPDATE(quantity) ON keys_fixture.virtual_key_balance TO 'fixture_keys'@'127.0.0.1';"
    echo "CREATE USER 'fixture_votes'@'127.0.0.1' IDENTIFIED BY '$votes' REQUIRE SSL;"
    echo "GRANT SELECT ON votes_fixture.* TO 'fixture_votes'@'127.0.0.1';"
    echo "GRANT INSERT(delivery_id,reason) ON votes_fixture.vote_key_hold TO 'fixture_votes'@'127.0.0.1';"
    echo "CREATE USER 'fixture_health'@'127.0.0.1' IDENTIFIED BY '$health' REQUIRE SSL;"
    echo "GRANT SELECT(singleton,network) ON votes_fixture.vote_scope TO 'fixture_health'@'127.0.0.1';"
    echo "GRANT SELECT(reason) ON votes_fixture.vote_key_hold TO 'fixture_health'@'127.0.0.1';"
    echo "GRANT INSERT ON votes_fixture.vote_delivery TO 'fixture_votes'@'127.0.0.1';"
    echo "GRANT UPDATE(lease_token,lease_until,delivered_at) ON votes_fixture.vote_delivery TO 'fixture_votes'@'127.0.0.1';"
    if [[ ${CHECK_OPERATOR_KIT:-0} == 1 ]]; then
        echo "CREATE USER 'kit_gateway'@'127.0.0.1' IDENTIFIED BY '$kit_gateway' REQUIRE SSL;"
        echo "CREATE USER 'kit_bridge'@'127.0.0.1' IDENTIFIED BY '$kit_bridge' REQUIRE SSL;"
        echo "CREATE USER 'kit_realm'@'127.0.0.1' IDENTIFIED BY '$kit_realm' REQUIRE SSL;"
        echo "CREATE USER 'kit_health'@'127.0.0.1' IDENTIFIED BY '$kit_health' REQUIRE SSL;"
        for role in gateway bridge realm health; do
            schema=votes_fixture; [[ $role != realm ]] || schema=keys_fixture
            python3 operator/grants.py "$role" "$schema" "kit_$role" 127.0.0.1 | grep -E '^(GRANT |ALTER USER )'
        done
    fi
    if [[ ${CHECK_SCHEMA_UPGRADE:-0} == 1 ]]; then
        echo "CREATE USER 'fixture_ingress'@'127.0.0.1' IDENTIFIED BY '$votes' REQUIRE SSL;"
        echo "CREATE USER 'fixture_upgrade'@'127.0.0.1' IDENTIFIED BY '$upgrade' REQUIRE SSL;"
        for schema in votes_prior keys_prior votes_copy keys_copy; do
            [[ "$schema" =~ ^(votes|keys)_(prior|copy)$ ]]
            echo "CREATE DATABASE \`$schema\`;"
            echo "GRANT ALL ON \`$schema\`.* TO 'fixture_upgrade'@'127.0.0.1' WITH GRANT OPTION;"
        done
        echo "GRANT SELECT ON votes_fixture.* TO 'fixture_upgrade'@'127.0.0.1';"
        echo "GRANT SELECT ON keys_fixture.* TO 'fixture_upgrade'@'127.0.0.1';"
        echo "GRANT SELECT ON votes_copy.* TO 'fixture_votes'@'127.0.0.1';"
        echo "GRANT INSERT ON votes_copy.* TO 'fixture_votes'@'127.0.0.1';"
        echo "GRANT SELECT,INSERT ON keys_copy.* TO 'fixture_keys'@'127.0.0.1';"
        echo "GRANT SELECT ON votes_copy.* TO 'fixture_health'@'127.0.0.1';"
    fi
} | "$DB" --no-defaults "${labuser[@]}" --bootstrap --basedir="$MARIADB_TOOLS/usr" --datadir="$root/data" --socket= --skip-networking --innodb-use-native-aio=0 > "$root/bootstrap.log" 2>&1 || { echo 'Disposable database bootstrap failed; no configuration or SQL is logged.' >&2; exit 1; }
start_db() {
"$DB" --no-defaults "${labuser[@]}" --basedir="$MARIADB_TOOLS/usr" --datadir="$root/data" --socket= --bind-address=127.0.0.1 \
    --innodb-flush-log-at-trx-commit=1 --port="$port" --pid-file="$root/db.pid" --skip-name-resolve --innodb-use-native-aio=0 --require-secure-transport=ON \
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
jar=gateway/work/gateway/build/gateway.jar
if [[ ${CHECK_OPERATOR_KIT:-0} == 1 ]]; then
    source tests/check-operator-runtime.sh
    exit
fi
if [[ ${CHECK_SCHEMA_UPGRADE:-0} == 1 ]]; then
    source tests/check-upgrade-fixture.sh
    exit
fi
if [[ ${CHECK_KEY_HOLDS:-0} != 1 ]]; then
"$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -cp "$jar" -d "$root/classes" tests/LegacyKeyContractCheck.java
FIX_KEYS="$keys" FIX_VOTES="$votes" FIX_ADMIN="$admin" "$JAVA_HOME/bin/java" -cp "$root/classes:$jar:$MARIADB_CONNECTOR" dev.igs.recovery.LegacyKeyContractCheck "$port" "$root/ca.pem"
    exit
fi
"$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -cp "$jar" -d "$root/classes" tests/HoldChecks.java
export FIX_KEYS="$keys" FIX_VOTES="$votes" FIX_ADMIN="$admin" FIX_HEALTH="$health"
export VOTE_HEALTH_ENDPOINT="localhost:$port/votes_fixture" VOTE_HEALTH_USER=fixture_health VOTE_HEALTH_CA="$root/ca.pem"
status() {
    local rc=0
    printf '%s\n' "$health" | "$JAVA_HOME/bin/java" -cp "$jar:$MARIADB_CONNECTOR" dev.igs.recovery.HoldStatusMain "$1" >"$root/status" 2>"$root/diag" || rc=$?
    [[ $rc == "$2" ]]
}
status igs 0
diff -u <(printf '%s\n' UNSUPPORTED_ID=0 MISSING_CATALOGUE_KEY=0 RECEIPT_CONFLICT=0) "$root/status"
echo 'PASS command-empty-accurate-exit-0'
status other 2
[[ ! -s "$root/status" ]] && grep -q '^UNKNOWN: .*expected network' "$root/diag"
echo 'PASS wrong-network-command-refuses-output'
run_phase() {
    "$JAVA_HOME/bin/java" -cp "$root/classes:$jar:$MARIADB_CONNECTOR" dev.igs.recovery.HoldChecks "$port" "$root/ca.pem" "$1"
}
run_phase before
status igs 3
diff -u <(printf '%s\n' UNSUPPORTED_ID=1 MISSING_CATALOGUE_KEY=1 RECEIPT_CONFLICT=2) "$root/status"
echo 'PASS actionable-counts-no-player-key-or-delivery-data'
[[ "$pid" == "$(cat "$root/db.pid")" && "$(readlink -f "/proc/$pid/exe")" == "$(realpath "$DB")" ]]
kill -TERM "$pid"; wait "$pid"; pid=""
status igs 2
[[ ! -s "$root/status" ]] && grep -q '^UNKNOWN:' "$root/diag"
echo 'PASS db-outage-command-unknown-not-zero'
sleep 5.5
start_db
run_phase after
status igs 3
diff -u <(printf '%s\n' UNSUPPORTED_ID=1 MISSING_CATALOGUE_KEY=2 RECEIPT_CONFLICT=2) "$root/status"
echo 'PASS operator-sees-newly-reconciled-hold-after-restart'
