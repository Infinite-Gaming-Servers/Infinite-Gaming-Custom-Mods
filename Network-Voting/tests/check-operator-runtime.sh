#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Called only inside the loopback database harness. No system service installation or real accounts.
[[ "$(readlink /proc/self/ns/net)" != "${ORIGINAL_NET_NS:?}" && "$root" == /tmp/igs-vote-key-contract.* && "$pid" == "$(cat "$root/db.pid")" ]]
: "${VOTE_ARTIFACTS:?prepared directory with exactly the current 16 artifacts}"
command -v bwrap >/dev/null
say(){ printf 'PASS %s\n' "$1"; }
mkdir -p "$root"/{repo/operator,repo/gateway,inputs,stage-parent,gateway,bridge,health}
cp operator/kit.py "$root/repo/operator/"
cp gateway/ARTIFACTS.sha256 "$root/repo/gateway/"
cp -r --no-preserve=ownership,mode "$VOTE_ARTIFACTS"/{runtime,claimants} "$root/inputs/"
chmod -R go-w "$root/repo" "$root/inputs" "$root/stage-parent"
printf '127.0.0.1 localhost\n' >"$root/hosts"
base=(--die-with-parent --unshare-user --unshare-pid --unshare-ipc --unshare-uts --cap-drop ALL --new-session --clearenv
      --setenv PATH /usr/bin:/bin --setenv LANG C.UTF-8 --chdir / --ro-bind /usr /usr --symlink usr/bin /bin --symlink usr/lib /lib --symlink usr/lib64 /lib64
      --dir /etc --ro-bind "$root/hosts" /etc/hosts --ro-bind /etc/java-21-openjdk /etc/java-21-openjdk
      --proc /proc --dev /dev --tmpfs /tmp --dir /opt --dir /run)
stage(){ bwrap "${base[@]}" --uid 1200 --gid 1200 --ro-bind "$root/repo" /repo --ro-bind "$root/inputs" /inputs --bind "$root/stage-parent" /output --remount-ro / \
        -- /usr/bin/python3 -I /repo/operator/kit.py stage /inputs /output/reviewed "$@"; }
stage >"$root/dry"
[[ ! -e "$root/stage-parent/reviewed" ]] && grep -q 'verified 16 artifact pins' "$root/dry"
say verified-inactive-operator-dry-run
stage --stage-inactive >"$root/stage"
stage_tree="$root/stage-parent/reviewed"
[[ $(find "$stage_tree" -name '*.jar' | wc -l) == 16 && $(stat -c '%a' "$stage_tree/runtime/gateway.jar") == 444 ]]
say immutable-inactive-stage-created-without-starting-services
for role in gateway bridge health;do
    chmod 700 "$root/$role";cp "$root/ca.pem" "$root/$role/db-ca.pem";printf '%s\n' "$role" >"$root/$role/$role.marker"
done
pw1=$(openssl rand -hex 20);pw2=$(openssl rand -hex 20)
export P12_GEN="$pw1" TRUST_GEN="$pw2"
openssl pkcs12 -export -out "$root/bridge/identity.p12" -inkey "$root/server.key" -in "$root/server.pem" -passout env:P12_GEN
"$JAVA_HOME/bin/keytool" -importcert -noprompt -alias disposable-ca -file "$root/ca.pem" -keystore "$root/bridge/trust.p12" -storetype PKCS12 -storepass:env TRUST_GEN >/dev/null 2>&1
unset P12_GEN TRUST_GEN
cp "$root/server.pem" "$root/bridge/realm.pem"
printf '%s\n' "$pw1" >"$root/bridge/keystore.password";printf '%s\n' "$pw2" >"$root/bridge/truststore.password"
cred=/run/role-credentials
cat >"$root/gateway/gateway.properties" <<PROPS
bind.host=127.0.0.1
bind.port=25527
reward.key=normal
reward.amount=1
provider.fixture=$(openssl rand -hex 24)
player.fixture=$(cat /proc/sys/kernel/random/uuid),target
database.endpoint=localhost:$port/votes_fixture
database.user=kit_gateway
database.password=$kit_gateway
database.ca=$cred/db-ca.pem
database.network=igs
PROPS
cat >"$root/bridge/bridge.properties" <<PROPS
bind.host=127.0.0.1
bind.port=25528
votes.endpoint=localhost:$port/votes_fixture
votes.user=kit_bridge
votes.password=$kit_bridge
votes.ca=$cred/db-ca.pem
votes.network=igs
realm.target.endpoint=localhost:$port/keys_fixture
realm.target.user=kit_realm
realm.target.password=$kit_realm
realm.target.ca=$cred/db-ca.pem
realm.target.certificate=$cred/realm.pem
tls.keystore=$cred/identity.p12
tls.truststore=$cred/trust.p12
PROPS
cat >"$root/health/health.properties" <<PROPS
health.scope=votes
scope.expected=igs
database.endpoint=localhost:$port/votes_fixture
database.user=kit_health
database.password=$kit_health
database.ca=$cred/db-ca.pem
PROPS
chmod 600 "$root"/gateway/* "$root"/bridge/* "$root"/health/*
cat >"$root/role-check.py" <<'PY'
import os,pathlib,sys,subprocess,signal,time
role,uid,mode,*rest=sys.argv[1:]
assert os.geteuid()==int(uid)!=0
assert os.statvfs('/opt/igs').f_flag & os.ST_RDONLY
assert os.statvfs('/run/role-credentials').f_flag & os.ST_RDONLY
own=pathlib.Path('/run/role-credentials')
assert (own/(role+'.marker')).read_text().strip()==role
assert not any((own/(r+'.marker')).exists() for r in ('bridge','gateway','health') if r!=role)
assert not (own/'keystore.password').exists() if role!='bridge' else (own/'keystore.password').exists()
status=pathlib.Path('/proc/self/status').read_text()
assert 'NoNewPrivs:\t1' in status and 'CapEff:\t0000000000000000' in status
print('ROLE_ISOLATION_OK',role,'uid='+uid,flush=True)
cmd=['/usr/bin/python3','-I','/opt/igs/kit.py',*rest]
if mode!='supervise': os.execv(cmd[0],cmd)
# The test supervisor owns only its own child and its stop pipe. No inspection from another namespace.
with subprocess.Popen(cmd,stdin=subprocess.DEVNULL) as child:
    try:
        proc=pathlib.Path('/proc')/str(child.pid)
        for _ in range(180):
            if child.poll() is not None:raise SystemExit('service exited before JVM exec')
            if (proc/'comm').read_text().strip()=='java':break
            time.sleep(.05)
        else:raise SystemExit('JVM exec not observed')
        maps=(proc/'uid_map').read_text().split()
        assert maps[0]==uid and int(maps[2])==1
        assert 'NoNewPrivs:\t1' in (proc/'status').read_text()
        print('JVM_ROLE',uid,*[os.readlink(proc/'ns'/n) for n in ('mnt','pid','user')],flush=True)
        if sys.stdin.readline()!='stop\n':raise SystemExit('role supervision ended')
    finally:
        if child.poll() is None:child.send_signal(signal.SIGTERM)
        try:rc=child.wait(timeout=10)
        except subprocess.TimeoutExpired:
            child.kill();child.wait();raise SystemExit('service missed shutdown deadline')
    if rc not in (0,143,-15):raise SystemExit('unexpected service exit')
    print('ROLE_STOPPED',role,flush=True)
PY
role_run(){
    local role=$1 action=$2;shift 2
    local uid source priv=() launch=()
    case "$role" in gateway) uid=1201;;bridge)uid=1202;;health)uid=1203;;*)return 1;;esac
    source=${CRED_OVERRIDE:-$root/$role}
    if [[ ${WRITABLE_STAGE:-0} == 1 ]];then priv=(--bind "$stage_tree" /opt/igs);else priv=(--ro-bind "$stage_tree" /opt/igs);fi
    if [[ ${WRITABLE_STAGE:-0} == 1 ]];then launch=(/usr/bin/python3 -I /opt/igs/kit.py);else launch=(/usr/bin/python3 -I /opt/role-check.py "$role" "$uid" "${TEST_MODE:-run}");fi
    bwrap "${base[@]}" --uid "$uid" --gid "$uid" --setenv JAVA_TOOL_OPTIONS '-Digs.fixture.marker=should-not-reach-service' \
        --ro-bind "$JAVA_HOME" /opt/jdk "${priv[@]}" --ro-bind "$source" "$cred" --ro-bind "$root/role-check.py" /opt/role-check.py --remount-ro / \
        -- "${launch[@]}" run "$action" --release /opt/igs --java /opt/jdk/bin/java --credentials "$cred" "$@"
}
checkcode(){ local want=$1;shift;local rc=0; "$@" >"$root/single.out" 2>"$root/single.err" || rc=$?
    if [[ $rc != "$want" ]];then echo "role action returned $rc instead of $want" >&2; grep -E '^(Operator action refused|UNKNOWN:|REFUSED:|READY:|Traceback|[A-Za-z.]+Error:|Vote bridge|Vote gateway|Picked up JAVA_TOOL_OPTIONS)' "$root/single.err" >&2 || :;return 1;fi
}
checkcode 0 role_run bridge bridge-check;grep -q 'no listener opened' "$root/single.out"
say bridge-preflight-works-with-grant-plan-and-private-mounts
checkcode 0 role_run health health
diff -u <(printf '%s\n' UNSUPPORTED_ID=0 MISSING_CATALOGUE_KEY=0 RECEIPT_CONFLICT=0) <(grep -E '^[A-Z_]+=' "$root/single.out")
say health-is-zero-before-any-recorded-holds
checkcode 2 role_run gateway gateway;grep -q 'Operator action refused' "$root/single.err"
say start-without-explicit-staging-switch-refused
chmod 640 "$root/health/health.properties";checkcode 2 role_run health health
grep -q 'Operator action refused' "$root/single.err";chmod 600 "$root/health/health.properties"
say group-readable-role-config-refused-before-health-report
cp -r "$root/gateway" "$root/invalid-gateway"
sed -i 's/^reward.key=.*/reward.key=1vote/' "$root/invalid-gateway/gateway.properties"
CRED_OVERRIDE="$root/invalid-gateway" checkcode 2 role_run gateway gateway --reviewed-staging
grep -q 'Operator action refused' "$root/single.err"
say stale-key-rejected-by-kit-before-jvm-start
WRITABLE_STAGE=1 checkcode 2 role_run bridge bridge-check
grep -q 'Operator action refused' "$root/single.err"
say service-writable-stage-refused-even-with-valid-artifact-hashes
# Request orderly termination from a per-role supervisor outside the service JVM but inside its namespace.
mkfifo "$root/gateway.control" "$root/bridge.control"
exec {gateway_control}<>"$root/gateway.control";exec {bridge_control}<>"$root/bridge.control"
is_listening(){ local h;printf -v h '%04X' "$1";awk -v port=":$h" '$2 ~ (port "$") && $4=="0A" {seen=1} END {exit !seen}' /proc/net/tcp /proc/net/tcp6; }
gateway_parent=;bridge_parent=
stop_role(){ local role=$1 var="${1}_parent" cv="${1}_control";local p=${!var} fd=${!cv}
    if [[ -n $p ]];then printf 'stop\n' >&"$fd"; local rc=0;wait "$p" || rc=$?;printf -v "$var" '%s' '';[[ $rc == 0 ]] && grep -q "^ROLE_STOPPED $role$" "$root/$role.out";fi
}
clean_roles(){ stop_role gateway || :; stop_role bridge || :;cleanup; }
trap clean_roles EXIT
launch_role(){ local role=$1 num=$2 rdy=$3 p
    TEST_MODE=supervise role_run "$role" "$role" --reviewed-staging <"$root/$role.control" >"$root/$role.out" 2>"$root/$role.err" & p=$!
    printf -v "${role}_parent" '%s' "$p"
    for _ in {1..160};do
        if is_listening "$num" && grep -q "$rdy" "$root/$role.out" "$root/$role.err" && grep -q '^JVM_ROLE ' "$root/$role.out";then return 0;fi
        kill -0 "$p" 2>/dev/null || break;sleep 0.08
    done
    echo "$role failed to reach disposable service readiness" >&2;return 1
}
launch_role bridge 25528 'Vote bridge ready'
launch_role gateway 25527 'Vote gateway ready'
is_listening 25527 && is_listening 25528 && [[ $bridge_parent != "$gateway_parent" ]]
say concurrent-real-gateway-and-bridge-on-separate-ports
python3 - "$root" <<'PYNS'
import pathlib,sys
r=pathlib.Path(sys.argv[1])
def namespaces(role,uid):
    lines=(r/(role+'.out')).read_text().splitlines()
    if 'ROLE_ISOLATION_OK '+role+' uid='+uid not in lines: raise SystemExit('missing role identity')
    v=next(x.split() for x in lines if x.startswith('JVM_ROLE '))
    assert v[1]==uid and len(v)==5
    return v[2:]
assert all(x!=y for x,y in zip(namespaces('bridge','1202'),namespaces('gateway','1201')))
PYNS
say distinct-live-jvm-user-mount-and-pid-namespaces
! grep -q 'Picked up JAVA_TOOL_OPTIONS' "$root/gateway.err" "$root/bridge.err" || exit 1
say launcher-starts-both-jvms-without-inherited-java-options
# Only synthetic protected values; check files privately and print no matching values.
python3 - "$root" <<'PY'
import pathlib,sys
r=pathlib.Path(sys.argv[1])
values=set()
for role in ['gateway','bridge','health']:
    for line in (r/role/(role+'.properties')).read_text().splitlines():
        k,v=line.split('=',1)
        if k.endswith('.password') or k.startswith('provider.'):values.add(v.encode())
for n in ('truststore.password','keystore.password'):values.add((r/'bridge'/n).read_bytes().strip())
for n in ('gateway.out','gateway.err','bridge.out','bridge.err'):
    data=(r/n).read_bytes()
    if any(value in data for value in values):raise SystemExit("sensitive value in scoped service log")
PY
say service-startup-logs-contain-no-generated-secrets
stop_role gateway
! is_listening 25527 || exit 1;is_listening 25528;kill -0 "$bridge_parent"
say independent-gateway-shutdown-leaves-same-bridge-listening
kept=$bridge_parent;launch_role gateway 25527 'Vote gateway ready'
[[ $bridge_parent == "$kept" ]] && is_listening 25527
say gateway-restart-leaves-bridge-process-and-stage-intact
stop_role bridge
! is_listening 25528 || exit 1;is_listening 25527
say bridge-shutdown-releases-only-bridge-listener
stop_role gateway
# Feed a synthetic, already-held row to the operator role; no vote, session or grant is simulated.
MYSQL_PWD="$admin" "$CLIENT" --no-defaults --protocol=tcp --host=localhost --port="$port" --ssl-ca="$root/ca.pem" --ssl-verify-server-cert --user=fixture_admin votes_fixture <<'SQL'
SET @id=UNHEX(REPLACE(UUID(),'-',''));SET @player=UNHEX(REPLACE(UUID(),'-',''));
INSERT INTO vote_delivery(id,service,account,voted_at_ms,player,destination,key_id,quantity)
 VALUES(@id,'fixture','fixture',1,@player,'target','Old.Key',1);
INSERT INTO vote_key_hold(delivery_id,reason) VALUES(@id,'UNSUPPORTED_ID');
SQL
checkcode 3 role_run health health
diff -u <(printf '%s\n' UNSUPPORTED_ID=1 MISSING_CATALOGUE_KEY=0 RECEIPT_CONFLICT=0) <(grep -E '^[A-Z_]+=' "$root/single.out")
say operator-returns-actionable-hold-with-both-game-services-stopped
[[ "$pid" == "$(cat "$root/db.pid")" && "$(readlink -f "/proc/$pid/exe")" == "$(realpath "$DB")" ]]
kill -TERM "$pid";wait "$pid";pid=""
checkcode 2 role_run health health;grep -q '^UNKNOWN:' "$root/single.err";! grep -q '^UNSUPPORTED_ID=' "$root/single.out" || exit 1
say operator-outage-returns-unknown-not-zero
start_db;checkcode 3 role_run health health;grep -q '^UNSUPPORTED_ID=1$' "$root/single.out"
say independently-restarted-health-process-recovers-persisted-hold
