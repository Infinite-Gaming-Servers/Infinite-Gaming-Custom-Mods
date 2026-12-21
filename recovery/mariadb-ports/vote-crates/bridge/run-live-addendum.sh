# Sourced by the disposable run-live fixture after DB startup. No customer-facing entry point.
set -euo pipefail
shadow=$(openssl rand -hex 18)
{
    echo "CREATE DATABASE keys_shadow; USE keys_shadow;"
    cat sql/install-keys.sql
    echo "INSERT INTO crate_realm VALUES (1,'shadow');"
    echo "INSERT INTO virtual_key_catalog VALUES ('normal');"
    echo "CREATE USER 'fixture_shadow'@'127.0.0.1' IDENTIFIED BY '$shadow' REQUIRE SSL;"
    echo "GRANT SELECT,INSERT,UPDATE ON keys_shadow.* TO 'fixture_shadow'@'127.0.0.1';"
} | MYSQL_PWD="$admin" "$CLIENT" --no-defaults --protocol=tcp --host=localhost --port="$port" --ssl-ca="$root/ca.pem" --ssl-verify-server-cert --user=fixture_admin
tls_password=$(openssl rand -hex 18)
export tls_password
for leaf in server allowed second unknown; do
  cn=$leaf
  if [[ $leaf == server ]]; then cn=localhost; fi
  if [[ $leaf == unknown ]]; then cn=allowed; fi
  openssl req -newkey rsa:2048 -nodes -subj "/CN=$cn" -keyout "$root/$leaf-bridge.key" -out "$root/$leaf-bridge.csr" >/dev/null 2>&1
  if [[ $leaf == server ]]; then
      printf '%s\n' 'subjectAltName=DNS:localhost' 'extendedKeyUsage=serverAuth' > "$root/$leaf-bridge.ext"
  else
      printf '%s\n' 'extendedKeyUsage=clientAuth' > "$root/$leaf-bridge.ext"
  fi
  openssl x509 -req -days 1 -in "$root/$leaf-bridge.csr" -CA "$root/ca.pem" -CAkey "$root/ca.key" -CAcreateserial \
      -extfile "$root/$leaf-bridge.ext" -out "$root/$leaf.pem" >/dev/null 2>&1
  openssl pkcs12 -export -inkey "$root/$leaf-bridge.key" -in "$root/$leaf.pem" -certfile "$root/ca.pem" \
      -passout env:tls_password -out "$root/$leaf.p12" >/dev/null 2>&1
done
bridge_cp="gateway/build/gateway.jar:gateway/build/nuvotifier-core.jar:gateway/vendor/*:$root/classes"
"$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -cp "$bridge_cp" -d "$root/classes" \
    $(find bridge/tests -name '*.java' -type f)
FIX_TLS_PASS="$tls_password" FIX_KEYS="$keys" FIX_VOTES="$votes" FIX_SHADOW="$shadow" \
    "$JAVA_HOME/bin/java" -cp "$bridge_cp" dev.igs.recovery.BridgeChecks "$port" "$root" "$root/ca.pem"
