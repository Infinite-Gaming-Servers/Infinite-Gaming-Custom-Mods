#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# A disposable Fabric GameTest and loopback-only MariaDB. No production data or accounts.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
: "${FABRIC_RUNTIME:?Pinned Minecraft 1.21.1 Fabric API/GameTest runtime}"
: "${JAVA_HOME:?Java 21 JDK}"
: "${MC_INTERMEDIARY:?Exact remapped dedicated server}"
: "${FABRIC_COMPILE_CP:?Pinned Fabric/Mixin/server compile classpath}"
: "${MARIADB_CONNECTOR:?Pinned Connector/J 3.5.11}"
r=$(realpath "$FABRIC_RUNTIME")
test "$(sha1sum "$r/server.jar"|cut -d' ' -f1)" = 59353fb40c36d304f2035d51e7d6e6baa98dc05c
test "$(sha256sum "$r/mods/fabric-api.jar"|cut -d' ' -f1)" = 1cb46442dda6d3be9979a2619610eb1c1f6641cd7ed7cb3eec058589ce9eed46
test "$(sha256sum "$r/mods/fabric-gametest.jar"|cut -d' ' -f1)" = 8d7efad10a5ed4c5eec43f134f9e441f0d09ca6c442ee67f16ee18b054a5f6b4
bash build-native.sh
: "${MARIADB_TOOLCHAIN:?Verified unpacked Debian MariaDB packages}"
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
    cat schema/schema.sql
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



export SKILLWORK_MARIADB_HOST=localhost SKILLWORK_MARIADB_CA="$SK_FIXTURE_CA" SKILLWORK_MARIADB_USER="$SK_FIXTURE_USER" SKILLWORK_MARIADB_SCHEMA="$SK_FIXTURE_SCHEMA" SKILLWORK_MARIADB_PASSWORD="$SK_FIXTURE_PASSWORD" SKILLWORK_MARIADB_PORT="$SK_FIXTURE_PORT" SKILLWORK_WORLD="$SK_FIXTURE_WORLD" SKILLWORK_GATHERING_PREVIEW=1
s="$p/server";mkdir -p "$s"/{mods,proof,.fabric,tmp} "$p/classes"
ln -s "$r/server.jar" "$s/server.jar";ln -s "$r/.fabric/remappedJars" "$s/.fabric/remappedJars"
ln -s "$r/libraries" "$s/libraries";ln -s "$r/versions" "$s/versions"
cp "$r"/mods/{fabric-api.jar,fabric-gametest.jar} "$s/mods/";cp build/skillwork-fabric.jar "$s/mods"
"$JAVA_HOME/bin/javac" -proc:none -Xlint:all -Werror -cp "build/skillwork-fabric.jar:$MC_INTERMEDIARY:$FABRIC_COMPILE_CP" -d "$p/classes" tests/ores/java/*.java
"$JAVA_HOME/bin/jar" --create --date=2024-01-01T00:00:00Z --file "$s/mods/skillwork-ore-test.jar" -C "$p/classes" . -C tests/ores/resources .
printf 'eula=false\n' >"$s/eula.txt"
printf 'server-ip=127.0.0.1\nserver-port=0\nonline-mode=true\nspawn-protection=0\n' >"$s/server.properties"
java=("$JAVA_HOME/bin/java" -Xmx950m -XX:ActiveProcessorCount=2 -Djava.net.preferIPv4Stack=true -Dlog4j2.disableJmx=true
 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=9 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=9 "-Djava.io.tmpdir=$s/tmp")
# The test JVM must not connect to non-loopback hosts or accept a remote socket.
mkdir -p "$p/net-guard"
"$JAVA_HOME/bin/javac" -proc:none -d "$p/net-guard" tests/ores/loopback/LocalOnly.java
printf 'Premain-Class: LocalOnly\n\n' >"$p/guard.mf"
"$JAVA_HOME/bin/jar" --create --manifest "$p/guard.mf" --file "$p/loopback-test-only.jar" -C "$p/net-guard" .
java+=(-Djava.security.manager=allow "-javaagent:$p/loopback-test-only.jar")
java+=(-Dfabric-api.gametest -Dfabric-api.gametest.report-file=proof/ores.xml -Dfabric.gameJarPath=server.jar -cp "$r/libs/*" net.fabricmc.loader.impl.launch.knot.KnotServer nogui)
finger(){ query -e 'SELECT HEX(world),revision FROM skillwork_world;SELECT HEX(event),HEX(player),skill,delta FROM skillwork_receipt ORDER BY event;SELECT HEX(player),skill,xp FROM skillwork_xp ORDER BY player;' | sha256sum | cut -d' ' -f1; }
restart_sql(){
 kill -KILL "$pid";set +e;wait "$pid" 2>/dev/null;status=$?;set -e;test "$status" = 137;unset pid
 "$sbin" --no-defaults --basedir="$base" --datadir="$p/data" --socket='' --bind-address=127.0.0.1 --port="$port" --skip-name-resolve --ssl-ca="$p/ca.pem" --ssl-cert="$p/server.pem" --ssl-key="$p/server.key" --require-secure-transport=ON --innodb-flush-log-at-trx-commit=1 --log-error="$p/reopened.log" >"$p/reopened.stderr" 2>&1 &
 pid=$!
 for i in $(seq 1 30);do if query -e 'SELECT 1' >/dev/null 2>&1;then break;fi;kill -0 "$pid";sleep 1;done
 test "$before" = "$(finger)";echo 'PASS FABRIC-ORE-SQL actual SIGKILL/reopen preserved entire ledger'
}
for phase in 0 1 2; do
 export SK_FIXTURE_PHASE="$phase"
 if [[ "$phase" != 0 ]];then restart_sql;fi
 if [[ "$phase" = 2 ]];then test -d "$s/world/region";mv "$s/world" "$p/previous-test-world";fi
 (cd "$s" && "${java[@]}") >"$p/game-$phase.log" 2>&1 || { tail -80 "$p/game-$phase.log" >&2;exit 1; }
 test -s "$s/proof/ores.xml";grep -q 'testsuite' "$s/proof/ores.xml";! grep -q '<failure' "$s/proof/ores.xml"
 grep -E 'PASS FABRIC-ORE ' "$p/game-$phase.log" | sed 's/^.*PASS FABRIC-ORE /PASS FABRIC-ORE /'
 test "$(query -e 'SELECT COUNT(*),COUNT(DISTINCT event),MIN(skill),MAX(skill),COUNT(DISTINCT player) FROM skillwork_receipt')" = "$(printf '19\t19\t1\t1\t1')"
 test "$(query -e 'SELECT GROUP_CONCAT(delta ORDER BY delta) FROM skillwork_receipt')" = '300,400,500,600,700,750,800,900,900,1000,1300,1300,1300,1400,1700,1900,2400,3600,7777'
 test "$(query -e 'SELECT COUNT(*),MIN(xp) FROM skillwork_xp')" = "$(printf '1\t29527')"
 test "$(query -e 'SELECT revision FROM skillwork_world')" = 19
 query -e 'SELECT HEX(event),HEX(player),skill,delta FROM skillwork_receipt' | python3 tests/verify-ore-receipts.py "$s/proof/ore-sites"
 if [[ "$phase" = 0 ]];then before=$(finger);else test "$before" = "$(finger)";fi
 echo "PASS FABRIC-ORE-SQL phase $phase: 19 durable, distinct Mining receipts, 29527 XP, no other owner or skill"
 grep -qx 'eula=false' "$s/eula.txt"
done
