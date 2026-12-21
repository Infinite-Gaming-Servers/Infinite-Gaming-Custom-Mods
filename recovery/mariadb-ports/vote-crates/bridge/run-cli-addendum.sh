# Sourced by the disposable run-live fixture after exactly two isolated realm databases are established.
set -euo pipefail
cli_port=${FIXTURE_BRIDGE_CLI_PORT:-25528}
"$JAVA_HOME/bin/keytool" -importcert -alias fixture-ca -file "$root/ca.pem" -storetype PKCS12 \
  -keystore "$root/cli-trust.p12" -storepass:env tls_password -noprompt >/dev/null 2>&1
cat > "$root/cli.properties" <<EOF
bind.port=$cli_port
tls.keystore=$root/server.p12
tls.truststore=$root/cli-trust.p12
votes.endpoint=localhost:$port/votes_prod
votes.user=fixture_votes
votes.password=$votes
votes.ca=$root/ca.pem
votes.network=igs
realm.target.certificate=$root/allowed.pem
realm.target.endpoint=localhost:$port/keys_prod
realm.target.user=fixture_keys
realm.target.password=$keys
realm.target.ca=$root/ca.pem
realm.shadow.certificate=$root/second.pem
realm.shadow.endpoint=localhost:$port/keys_shadow
realm.shadow.user=fixture_shadow
realm.shadow.password=$shadow
realm.shadow.ca=$root/ca.pem
EOF
env IGS_BRIDGE_KEYSTORE_PASSWORD="$tls_password" IGS_BRIDGE_TRUSTSTORE_PASSWORD="$tls_password" \
   "$JAVA_HOME/bin/java" -cp "$bridge_cp" dev.igs.recovery.bridge.BridgeMain "$root/cli.properties" > "$root/cli.log" 2>&1 &
bridge_pid=$!
trap 'kill -TERM "$bridge_pid" 2>/dev/null || :; wait "$bridge_pid" 2>/dev/null || :; cleanup' EXIT
for _ in {1..80}; do
    if grep -q 'Vote bridge ready on loopback' "$root/cli.log"; then break; fi
    if ! kill -0 "$bridge_pid" 2>/dev/null; then cat "$root/cli.log"; exit 1; fi
    sleep 0.15
done
FIX_TLS_PASS="$tls_password" FIX_KEYS="$keys" FIX_VOTES="$votes" "$JAVA_HOME/bin/java" \
    -cp "$bridge_cp" dev.igs.recovery.BridgeCliChecks "$port" "$cli_port" "$root/ca.pem" "$root"
kill -TERM "$bridge_pid"
wait "$bridge_pid" 2>/dev/null || :
bridge_pid=""
trap 'if [[ -n ${gpid:-} ]]; then kill -TERM "$gpid" 2>/dev/null || :; wait "$gpid" 2>/dev/null || :; fi; cleanup' EXIT
sed "s/votes.network=igs/votes.network=wrong-fixture/" "$root/cli.properties" > "$root/cli-wrong.properties"
if env IGS_BRIDGE_KEYSTORE_PASSWORD="$tls_password" IGS_BRIDGE_TRUSTSTORE_PASSWORD="$tls_password" \
    "$JAVA_HOME/bin/java" -cp "$bridge_cp" dev.igs.recovery.bridge.BridgeMain "$root/cli-wrong.properties" > "$root/wrong.log" 2>&1; then
    echo 'Wrong database scope should never start' >&2
    exit 1
fi
if grep -q 'Vote bridge ready on loopback' "$root/wrong.log"; then exit 1; fi
echo 'PASS C2 standalone bridge refuses wrong network database before listening'
