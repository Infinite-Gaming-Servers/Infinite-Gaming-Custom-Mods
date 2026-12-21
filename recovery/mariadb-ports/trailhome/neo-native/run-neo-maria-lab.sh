#!/usr/bin/env bash
set -euo pipefail
d="$(realpath "${MARIADB_ROOT:?Set MARIADB_ROOT to a private unpacked Debian signed MariaDB 11.8.9 fixture toolchain}")"
expected=23d1d333be984acd6991140c77dddb47b0cca4ab0bdc5f802612b992d15101b5
[[ $(sha256sum "$d/usr/sbin/mariadbd" | cut -d' ' -f1) == "$expected" ]] || { echo "Wrong exact lab daemon" >&2; exit 1; }
export LD_LIBRARY_PATH="$d/usr/lib/x86_64-linux-gnu"
r=$(mktemp -d /tmp/trailhome-native-db.XXXXXXXX)
dbpid=''
port="$(python3 - <<'PORT'
import socket
with socket.socket() as s:
    s.bind(('127.0.0.1', 0))
    print(s.getsockname()[1])
PORT
)"
cp lab/config/huskhomes/config.yml "$r/original-config.yml"
cleanup() {
 if [[ -n "$dbpid" ]]; then kill "$dbpid" 2>/dev/null || true; wait "$dbpid" 2>/dev/null || true; fi
 cp "$r/original-config.yml" lab/config/huskhomes/config.yml
 rm -rf "$r"
}
trap cleanup EXIT
mkdir "$r/data"
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost -addext subjectAltName=DNS:localhost -keyout "$r/key.pem" -out "$r/cert.pem" >"$r/openssl.log" 2>&1
"$d/usr/bin/mariadb-install-db" --basedir="$d/usr" --datadir="$r/data" --auth-root-authentication-method=normal --skip-test-db >"$r/install.log" 2>&1 || { cat "$r/install.log"; exit 1; }
"$d/usr/sbin/mariadbd" --no-defaults --basedir="$d/usr" --datadir="$r/data" --pid-file="$r/server.pid" --log-error="$r/server.log" --socket= --port="$port" --bind-address=127.0.0.1 --skip-name-resolve --ssl-cert="$r/cert.pem" --ssl-key="$r/key.pem" --ssl-ca="$r/cert.pem" --require-secure-transport=ON --innodb-flush-log-at-trx-commit=1 &
dbpid=$!
cmd=("$d/usr/bin/mariadb" --protocol=TCP -h127.0.0.1 -P"$port" -uroot --ssl-ca="$r/cert.pem")
for i in $(seq 1 80); do
    if [[ -s "$r/server.pid" && "$(cat "$r/server.pid")" == "$dbpid" ]] &&
       "${cmd[@]}" -e 'select 1' >/dev/null 2>&1; then
        ready=1
        break
    fi
    kill -0 "$dbpid" 2>/dev/null || exit 1
    sleep .1
done
[[ ${ready:-0} == 1 ]]
secret="$(openssl rand -hex 20)"
"${cmd[@]}" <<SQL
CREATE DATABASE trailhome_qa_neo;
CREATE USER 'trailhome_qa'@'127.0.0.1' IDENTIFIED BY '$secret' REQUIRE SSL;
GRANT ALL ON trailhome_qa_neo.* TO 'trailhome_qa'@'127.0.0.1';
SQL
export TRAILHOME_QA_JDBC="jdbc:mariadb://localhost:$port/trailhome_qa_neo?sslMode=verify-full&serverSslCert=$r/cert.pem"
export TRAILHOME_QA_USER=trailhome_qa TRAILHOME_QA_PASSWORD="$secret"
export TRAILHOME_QA_PORT="$port" TRAILHOME_QA_CERT="$r/cert.pem"
python - <<'PY'
import pathlib,os,re
p=pathlib.Path('lab/config/huskhomes/config.yml')
s=p.read_text().replace('check_for_updates: true','check_for_updates: false').replace('teleport_warmup_time: 5','teleport_warmup_time: 0').replace('type: SQLITE','type: MARIADB').replace('port: 3306','port: '+os.environ['TRAILHOME_QA_PORT']).replace('database: huskhomes','database: trailhome_qa_neo').replace('username: root','username: trailhome_qa').replace('?autoReconnect=true&useSSL=false&useUnicode=true&characterEncoding=UTF-8','?sslMode=verify-full&serverSslCert='+os.environ['TRAILHOME_QA_CERT']).replace('    size: 12','    size: 2').replace('    idle: 12','    idle: 1')
s,count=re.subn(r'(?m)^    password:.*$',lambda _: '    password: '+os.environ['TRAILHOME_QA_PASSWORD'],s,count=1)
if count != 1:
    raise SystemExit('Expected one generated fixture database password entry')
p.write_text(s)
PY
export TRAILHOME_NEO_FIXTURE=1
: "${GRADLE_RUNNER:?Set the verified ModDev Gradle launcher path}"
grep -qx 'eula=false' lab/eula.txt
config_sha="$(sha256sum lab/config/huskhomes/config.yml | cut -d' ' -f1)"
timeout 150 bash "$GRADLE_RUNNER" -PnativeProof --offline runGameTestServer > native-neoforge.log 2>&1
grep -qx 'eula=false' lab/eula.txt
[[ $(sha256sum lab/config/huskhomes/config.yml | cut -d' ' -f1) == "$config_sha" ]]
echo "PASS existing config bytes were unchanged" > proof/config-check.txt
TRAILHOME_NEO_RESTART=1 timeout 150 bash "$GRADLE_RUNNER" -PnativeProof --offline runGameTestServer > native-restart.log 2>&1
[[ $(sha256sum lab/config/huskhomes/config.yml | cut -d' ' -f1) == "$config_sha" ]]
grep -qx 'eula=false' lab/eula.txt
echo "PASS existing config bytes and eula=false unchanged on restart" >> proof/config-check.txt
