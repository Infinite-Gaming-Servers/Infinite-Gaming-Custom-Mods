# Sourced by the disposable fixture after bridge TLS material exists.
set -euo pipefail
: "${FABRIC_FIXTURE_INPUT:?Verified Fabric 1.21.1 runtime directories and official test jars}"
NATIVE_TLS_DIR=$root
export NATIVE_TLS_DIR
"$JAVA_HOME/bin/keytool" -importcert -alias fixture-ca -file "$root/ca.pem" -storetype PKCS12 \
    -keystore "$root/trust.p12" -storepass:env tls_password -noprompt >/dev/null 2>&1
data=$(mktemp -d "$root/award.XXXXXX")
mkdir -p "$data"/{mods,proof,ext}
ln -s "$(realpath "$FABRIC_FIXTURE_INPUT/libs")" "$data/libs"
cp "$FABRIC_FIXTURE_INPUT/server.jar" "$data/"
cp "$FABRIC_FIXTURE_INPUT/mods/"{fabric-api,fabric-gametest}.jar "$data/mods/"
cp native-fabric/build/igs-vote-claims-fabric-1.21.1-staging.jar "$data/mods/"
cp native-fabric/build/qa-award.jar "$data/mods/"
cp gateway/build/gateway.jar "$data/ext/"
cp "$MARIADB_CONNECTOR" "$data/ext/"
guard=$(realpath native-fabric/build/guard.jar)
echo eula=false > "$data/eula.txt"
cat > "$data/loopback.policy" <<'POLICY'
grant {
    permission java.net.URLPermission "https://localhost:*/v1/players/-", "POST";
};
POLICY
(
  cd "$data"
  NATIVE_DB_PORT="$port" NATIVE_TLS_DIR="$root" FIX_KEYS="$keys" FIX_VOTES="$votes" FIX_TLS_PASS="$tls_password" \
  IGS_VOTE_KEYSTORE_PASSWORD="$tls_password" IGS_VOTE_TRUSTSTORE_PASSWORD="$tls_password" \
    "$JAVA_HOME/bin/java" -Xmx2g -Djava.security.manager=allow -Djava.security.policy==loopback.policy -javaagent:"$guard" \
      -Dfabric-api.gametest -Dfabric-api.gametest.report-file=proof/result.xml \
      -Dfabric.gameJarPath=server.jar -cp 'libs/*:ext/*' net.fabricmc.loader.impl.launch.knot.KnotServer nogui \
      > proof/console.log 2>&1
) || { grep -E -B2 -A12 "Caused by:|Exception|FAILED|PASS P" "$data/proof/console.log" | tail -200; exit 1; }
grep -E 'PASS P[0-9]+|All 1 required tests passed' "$data/proof/console.log" | sed -E 's/^.*\[STDOUT\]: //; s/^.*All 1 required tests passed/All 1 required tests passed/'
grep 'fabricawardgametest' "$data/proof/result.xml"
