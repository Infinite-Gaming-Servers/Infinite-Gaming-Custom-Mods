#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Sourced only inside the isolated temporary MariaDB harness, see tests/test-legacy-keys.sh.
[[ "$(readlink /proc/self/ns/net)" != "${ORIGINAL_NET_NS:?}" && "$root" == /tmp/igs-vote-key-contract.* && -s "$root/db.pid" ]]
: "${VOTE_MARIADB_DUMP:?Pinned MariaDB dump tool}" "${VOTE_VENDOR:?Pinned gateway dependency directory}"
printf '%s  %s\n' 9916a200e0d84ffdb4bd9489af5f320bf7d725a9300b29a24850aebb016de6e4 "$VOTE_MARIADB_DUMP" | sha256sum -c --status -
printf '%s  %s\n' b35fc208725dd8ef6b39a2dc07a20b406967ddab2ccb1f4627013fb19714a395 tests/prior-voting-schema/install-keys.sql \
  17bcdadb10a363d82e6bb736de22a448ec0179e86c222cac43906e07868af9a0 tests/prior-voting-schema/install-votes.sql | sha256sum -c --status -
opts=(--no-defaults --protocol=tcp --host=localhost --port="$port" --ssl-ca="$root/ca.pem" --ssl-verify-server-cert --user=fixture_upgrade)
sql(){ MYSQL_PWD="$upgrade" "$CLIENT" "${opts[@]}" -B -N "$@"; }
dump(){ MYSQL_PWD="$upgrade" "$VOTE_MARIADB_DUMP" "${opts[@]}" --single-transaction --skip-lock-tables --skip-triggers --no-tablespaces \
    --skip-comments --skip-dump-date --compact --hex-blob --order-by-primary --complete-insert "$@"; }
pass(){ printf 'PASS %s\n' "$1"; }
sql votes_prior <tests/prior-voting-schema/install-votes.sql
sql keys_prior <tests/prior-voting-schema/install-keys.sql
sql votes_prior <<'SQL'
INSERT INTO vote_scope VALUES(1,'fixture-network');
SET @player=UNHEX(REPLACE(UUID(),'-',''));
INSERT INTO vote_delivery(id,service,account,voted_at_ms,player,destination,key_id,quantity,delivered_at) VALUES
 (UNHEX(REPLACE(UUID(),'-','')),'site','paid',1,@player,'realm-a','normal',2,'2025-01-02 03:04:05.000006'),
 (UNHEX(REPLACE(UUID(),'-','')),'site','pending',2,@player,'realm-a','Promo.V1',1,NULL);
CREATE TABLE unrelated_app (id INT PRIMARY KEY, note VARBINARY(24));
INSERT INTO unrelated_app VALUES(1,'keep-votes');
SQL
sql keys_prior <<'SQL'
INSERT INTO crate_realm VALUES(1,'realm-a');
INSERT INTO virtual_key_catalog VALUES('normal');
SET @player=UNHEX(REPLACE(UUID(),'-',''));
INSERT INTO virtual_key_balance VALUES(@player,'normal',2);
INSERT INTO vote_key_receipt VALUES(UUID(),@player,'normal',2);
CREATE TABLE unrelated_app (id INT PRIMARY KEY, note VARBINARY(24));
INSERT INTO unrelated_app VALUES(1,'keep-keys');
SQL
for k in votes keys;do
    case "$k" in
        keys) order=(crate_realm virtual_key_catalog virtual_key_balance vote_key_receipt unrelated_app);;
        votes) order=(vote_scope vote_delivery unrelated_app);;
    esac
    dump "${k}_prior" "${order[@]}" >"$root/$k.snapshot.sql"
    sql "${k}_copy" <"$root/$k.snapshot.sql"
    dump --no-create-info "${k}_prior" >"$root/$k.before"
    dump --no-create-info "${k}_copy" >"$root/$k.restored"; cmp "$root/$k.before" "$root/$k.restored"
done
pass prior-populated-dumps-restore-identical-rows
export VOTE_SCHEMA_USER=fixture_upgrade VOTE_SCHEMA_CA="$root/ca.pem"
sc(){ local code=0 op=$1 db=$2 kind=$3 scope=$4 expect=$5; shift 5
    export VOTE_SCHEMA_ENDPOINT="localhost:$port/$db"
    printf '%s\n' "$upgrade" | "$JAVA_HOME/bin/java" -cp "$jar:$MARIADB_CONNECTOR" dev.igs.recovery.SchemaUpgradeMain "$op" "$kind" "$scope" "$@" >"$root/result" 2>"$root/issue" || code=$?
    if [[ $code != "$expect" ]]; then echo "Unexpected $op $db gate: $code (expected $expect)" >&2; cat "$root/result" "$root/issue" >&2; return 1;fi
}
flag=--writers-stopped-backups-verified
# Server credentials identify only these throwaway services. No vote or player login occurs.
tls_pass=$(openssl rand -hex 16);provider=$(openssl rand -hex 24)
export IGS_BRIDGE_KEYSTORE_PASSWORD="$tls_pass" IGS_BRIDGE_TRUSTSTORE_PASSWORD="$tls_pass"
openssl pkcs12 -export -out "$root/fixture.p12" -inkey "$root/server.key" -in "$root/server.pem" -passout env:IGS_BRIDGE_KEYSTORE_PASSWORD
"$JAVA_HOME/bin/keytool" -importcert -noprompt -alias fixture-ca -file "$root/ca.pem" -keystore "$root/trust.p12" -storetype PKCS12 -storepass:env IGS_BRIDGE_TRUSTSTORE_PASSWORD >/dev/null 2>&1
cat >"$root/gateway.properties" <<PROP
bind.host=127.0.0.1
bind.port=25527
reward.key=normal
reward.amount=1
provider.fixture=$provider
player.fixture=$(cat /proc/sys/kernel/random/uuid),realm-a
database.endpoint=localhost:$port/votes_copy
database.user=fixture_votes
database.password=$votes
database.ca=$root/ca.pem
database.network=fixture-network
PROP
cat >"$root/bridge.properties" <<PROP
bind.host=127.0.0.1
bind.port=25528
votes.endpoint=localhost:$port/votes_copy
votes.user=fixture_votes
votes.password=$votes
votes.ca=$root/ca.pem
votes.network=fixture-network
realm.realm-a.endpoint=localhost:$port/keys_copy
realm.realm-a.user=fixture_keys
realm.realm-a.password=$keys
realm.realm-a.ca=$root/ca.pem
realm.realm-a.certificate=$root/server.pem
tls.keystore=$root/fixture.p12
tls.truststore=$root/trust.p12
PROP
listener() (
    local service=$1 expected=$2 cfg="${3:-$root/$1.properties}" main probe p observed=0 code=0 ready
    if [[ $service == bridge ]];then main=bridge.BridgeMain; probe=25528;ready='Vote bridge ready';else main=gateway.GatewayMain;probe=25527;ready='Vote gateway ready';fi
    "$JAVA_HOME/bin/java" -cp "$jar:gateway/work/gateway/build/nuvotifier-core.jar:$VOTE_VENDOR/*" "dev.igs.recovery.$main" "$cfg" >"$root/service" 2>&1 &
    p=$!;trap 'if kill -0 "$p" 2>/dev/null;then kill -TERM "$p" 2>/dev/null || :;fi;wait "$p" 2>/dev/null || :' EXIT
    local hex;printf -v hex '%04X' "$probe"
    for _ in {1..140};do
        if awk -v port=":$hex" '$2 ~ (port "$") && $4=="0A" {seen=1} END {exit !seen}' /proc/net/tcp /proc/net/tcp6;then observed=1;fi
        if [[ $expected == ready && $observed == 1 ]] && grep -q "$ready" "$root/service";then return 0;fi
        if ! kill -0 "$p" 2>/dev/null;then break;fi;sleep 0.06
    done
    if [[ $expected == blocked ]] && ! kill -0 "$p" 2>/dev/null;then
        wait "$p" || code=$?;[[ $code == 2 && $observed == 0 ]] && ! grep -q "$ready" "$root/service" && return 0
    fi
    echo "Unexpected $service listener state; expected $expected" >&2;return 1
)
preflight(){ local rc=0
    "$JAVA_HOME/bin/java" -cp "$jar:$MARIADB_CONNECTOR" dev.igs.recovery.bridge.BridgeMain --check-config "$1" >"$root/preflight" 2>&1 || rc=$?
    [[ $rc == "$2" ]]
}
sc check votes_fixture ledger igs 0;sc check keys_fixture realm target 0
pass exact-fresh-operator-schema-both-stores
sc check votes_copy ledger fixture-network 3;sc check keys_copy realm realm-a 3
pass prior-classified-needs-upgrade-without-writing
listener gateway blocked; listener bridge blocked
pass prior-ledger-stops-both-real-listeners-before-bind
sc apply votes_copy ledger fixture-network 2
sc apply keys_copy realm wrong-realm 2 "$flag"
sc check keys_copy realm realm-a 3
pass missing-maintenance-flag-and-wrong-realm-refused
sql votes_copy -e 'ALTER TABLE vote_delivery DROP INDEX original_vote'
sc apply votes_copy ledger fixture-network 2 "$flag"
[[ $(sql votes_copy -e "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='vote_key_hold'") == 0 ]]
sql votes_copy -e 'ALTER TABLE vote_delivery ADD UNIQUE KEY original_vote(service,account,voted_at_ms), DROP INDEX next_for_player, ADD KEY next_for_player(player,destination,delivered_at,lease_until,voted_at_ms,id)'
pass changed-old-unique-vote-contract-no-ddl
(
    sql votes_copy -e "SELECT GET_LOCK(CONCAT('igs-vote-schema:',LEFT(SHA2(DATABASE(),256),40)),0);SELECT SLEEP(4)" >"$root/guard" &
    blocker=$!
    held=0
    for _ in {1..40};do
        if [[ $(sql votes_copy -e "SELECT IS_USED_LOCK(CONCAT('igs-vote-schema:',LEFT(SHA2(DATABASE(),256),40))) IS NOT NULL") == 1 ]];then held=1;break;fi;sleep 0.1
    done
    [[ $held == 1 ]];sc apply votes_copy ledger fixture-network 2 "$flag";grep -q 'Another schema operation holds the guard' "$root/issue"
    wait "$blocker"
)
sc check votes_copy ledger fixture-network 3
pass competing-operator-lock-refuses-duplicate-ddl-and-preserves-prior-shape
sc apply votes_copy ledger fixture-network 0 "$flag";grep -q '^APPLIED:' "$root/result"
sc check keys_copy realm realm-a 3
pass partial-two-store-upgrade-not-treated-as-complete
listener bridge blocked
preflight "$root/bridge.properties" 2
pass partial-realm-migration-blocks-real-bridge-listener
sc apply keys_copy realm realm-a 0 "$flag"
for k in keys votes;do
    case "$k" in
        keys) tables=(crate_realm unrelated_app virtual_key_balance virtual_key_catalog vote_key_receipt);;
        votes) tables=(unrelated_app vote_delivery vote_scope);;
    esac
    dump --no-create-info "${k}_copy" "${tables[@]}" >"$root/$k.upgraded"
    cmp "$root/$k.before" "$root/$k.upgraded"
    dump --no-create-info "${k}_prior" >"$root/$k.now";cmp "$root/$k.before" "$root/$k.now"
done
pass upgrade-preserves-source-copy-deliveries-receipts-balances-and-unrelated-data
sql votes_copy -e "INSERT INTO vote_key_hold(delivery_id,reason) SELECT id,'UNSUPPORTED_ID' FROM vote_delivery WHERE account='pending'"
sql keys_copy -e "INSERT INTO vote_missing_key_fence VALUES(UUID(),UNHEX(REPLACE(UUID(),'-','')),'absent',1)"
for k in keys votes;do dump --no-create-info "${k}_copy" >"$root/$k.with-holds";done
sc apply votes_copy ledger fixture-network 0 "$flag";grep -q '^CURRENT:' "$root/result"
sc apply keys_copy realm realm-a 0 "$flag";grep -q '^CURRENT:' "$root/result"
for k in keys votes;do dump --no-create-info "${k}_copy" >"$root/$k.twice";cmp "$root/$k.with-holds" "$root/$k.twice";done
pass retry-after-commit-preserves-existing-holds-and-fences
listener bridge ready;listener gateway ready
sql votes_copy -e "GRANT SELECT ON votes_copy.vote_scope TO 'fixture_ingress'@'127.0.0.1';GRANT SELECT,INSERT ON votes_copy.vote_delivery TO 'fixture_ingress'@'127.0.0.1'; GRANT REFERENCES ON votes_copy.vote_key_hold TO 'fixture_ingress'@'127.0.0.1'"
sed 's/^database.user=.*/database.user=fixture_ingress/' "$root/gateway.properties" >"$root/narrow-ingress.properties"
listener gateway ready "$root/narrow-ingress.properties"
rc=0; MYSQL_PWD="$votes" "$CLIENT" "${opts[@]}" --user=fixture_ingress votes_copy -e 'SELECT delivery_id FROM vote_key_hold LIMIT 0' >"$root/denial" 2>&1 || rc=$?
[[ $rc != 0 ]] && grep -q 'command denied' "$root/denial"
pass ingress-metadata-check-without-reading-hold-ids-or-writing-holds
# Occupy the bridge port while preflighting to prove this path does not open a listener.
(
    python3 -c 'import pathlib,socket,sys,time;s=socket.socket();s.bind(("127.0.0.1",25528));s.listen();pathlib.Path(sys.argv[1]).touch();time.sleep(25)' "$root/taken" &
    holder=$!;trap 'kill "$holder" 2>/dev/null || :;wait "$holder" 2>/dev/null || :' EXIT
    for _ in {1..50};do [[ -e "$root/taken" ]] && break;sleep 0.1;done;[[ -e "$root/taken" ]]
    preflight "$root/bridge.properties" 0 && grep -q 'no listener opened' "$root/preflight"
)
pass per-realm-operator-preflight-does-not-bind
cp "$root/bridge.properties" "$root/two.properties"
openssl req -newkey rsa:2048 -nodes -subj /CN=fixture-second-realm -keyout "$root/second.key" -out "$root/second.csr" >/dev/null 2>&1
openssl x509 -req -days 1 -in "$root/second.csr" -CA "$root/ca.pem" -CAkey "$root/ca.key" -CAcreateserial -out "$root/second.pem" >/dev/null 2>&1
sed -n 's/^realm\.realm-a\./realm.second./p' "$root/bridge.properties" | sed "s|^realm.second.certificate=.*|realm.second.certificate=$root/second.pem|" >>"$root/two.properties"
preflight "$root/two.properties" 2
pass additional-misconfigured-destination-blocks-whole-preflight
pass complete-schema-both-real-listeners-bind-in-isolated-fixture
sql keys_copy -e 'ALTER TABLE vote_missing_key_fence DROP PRIMARY KEY'
sc apply keys_copy realm realm-a 2 "$flag";listener bridge blocked
[[ $(sql keys_copy -e 'SELECT COUNT(*) FROM vote_missing_key_fence') == 1 ]]
sql keys_copy -e 'ALTER TABLE vote_missing_key_fence ADD PRIMARY KEY(delivery_id)'
pass same-name-realm-fence-missing-unique-key-refuses-start-and-repair
sql votes_copy -e 'ALTER TABLE vote_key_hold DROP FOREIGN KEY vote_key_hold_delivery'
sc apply votes_copy ledger fixture-network 2 "$flag";listener gateway blocked;listener bridge blocked
sql votes_copy -e 'ALTER TABLE vote_key_hold ADD CONSTRAINT vote_key_hold_delivery FOREIGN KEY(delivery_id) REFERENCES vote_delivery(id)'
pass hold-table-without-delivery-foreign-key-stops-both-listeners
sql votes_copy -e "ALTER TABLE vote_key_hold MODIFY reason ENUM('UNSUPPORTED_ID','RECEIPT_CONFLICT','MISSING_CATALOGUE_KEY') NOT NULL"
sc check votes_copy ledger fixture-network 2
sql votes_copy -e "ALTER TABLE vote_key_hold MODIFY reason ENUM('UNSUPPORTED_ID','MISSING_CATALOGUE_KEY','RECEIPT_CONFLICT') NOT NULL"
pass wrong-enum-contract-rejected-although-column-names-still-exist
# Separate SELECT-only diagnostic credentials have schema visibility but cannot record a hold.
sed -e 's/^votes.user=.*/votes.user=fixture_health/' -e "s/^votes.password=.*/votes.password=$health/" "$root/bridge.properties" >"$root/read-only.properties"
listener bridge blocked "$root/read-only.properties"
pass missing-runtime-hold-insert-privilege-refused-before-bind
[[ "$pid" == "$(cat "$root/db.pid")" && "$(readlink -f "/proc/$pid/exe")" == "$(realpath "$DB")" ]]
kill -TERM "$pid";wait "$pid";pid="";start_db
sc apply votes_copy ledger fixture-network 0 "$flag";grep -q '^CURRENT:' "$root/result"
sc apply keys_copy realm realm-a 0 "$flag";grep -q '^CURRENT:' "$root/result"
for k in keys votes;do dump --no-create-info "${k}_copy" >"$root/$k.restart"; cmp "$root/$k.with-holds" "$root/$k.restart";done
listener bridge ready;listener gateway ready
pass db-and-services-restart-with-original-records-and-fences
