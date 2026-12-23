# SPDX-License-Identifier: GPL-3.0-only
# Sourced inside test-legacy-keys.sh after its network isolation and database setup.
: "${VOTE_VENDOR:?directory containing the pinned gateway dependencies}"
vendor=$(realpath "$VOTE_VENDOR")
(cd "$vendor"; sha256sum -c --strict "$OLDPWD/gateway/checkpoint/gateway/dependency-sha256.txt")
export FIX_STORE=$(openssl rand -hex 24)
export FIX_KEYS="$keys" FIX_VOTES="$votes"
openssl req -newkey rsa:2048 -nodes -subj /CN=fixture-client -keyout "$root/client.key" -out "$root/client.csr" >/dev/null 2>&1
openssl x509 -req -days 1 -in "$root/client.csr" -CA "$root/ca.pem" -CAkey "$root/ca.key" -CAcreateserial -out "$root/client.pem" >/dev/null 2>&1
for role in server client; do
    openssl pkcs12 -export -name "$role" -in "$root/$role.pem" -inkey "$root/$role.key" -certfile "$root/ca.pem" \
        -passout env:FIX_STORE -out "$root/$role.p12"
done
"$JAVA_HOME/bin/keytool" -importcert -noprompt -alias testroot -storetype PKCS12 -storepass:env FIX_STORE \
    -keystore "$root/trust.p12" -file "$root/ca.pem"
cp="$jar:gateway/work/gateway/build/nuvotifier-core.jar:$vendor/*"
"$JAVA_HOME/bin/javac" --release 17 -proc:none -Xlint:all,-classfile -Werror -cp "$cp" -d "$root/classes" tests/LoopbackVoteCheck.java
for target in forge-1.19.2 forge-1.20.1 neoforge-1.21.1 fabric-1.21.1; do
    candidate="$target/build/candidate-a.jar"
    test -f "$candidate"
    timeout 90 "$JAVA_HOME/bin/java" -ea -XX:ActiveProcessorCount=2 -cp "$candidate:$root/classes:$cp" LoopbackVoteCheck "$port" "$root" "$candidate"
done
