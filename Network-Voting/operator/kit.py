#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Linux direct voting operator actions: audited staging only, no activation or automatic enrollment."""
import argparse
import hashlib
import ipaddress
import os
import re
import stat
import sys
import uuid
from pathlib import Path

SAFE_PATH = r"/(?:[A-Za-z0-9_.-]+/)*[A-Za-z0-9_.-]+\Z"
SLUG = r"[a-z0-9][a-z0-9_-]{0,63}"
IDENT = r"[A-Za-z0-9_]{1,64}"
VALUE = r"[A-Za-z0-9_:@.!/,-]+"
MAX = 4_194_304
HERE = Path(__file__).resolve().parent
O_DIR = os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW | os.O_CLOEXEC
O_FILE = os.O_RDONLY | os.O_NOFOLLOW | os.O_CLOEXEC
UID = os.geteuid()
CERT_KEYS = frozenset(("tls.keystore", "tls.truststore"))
CRED_BASENAMES = {"gateway":"gateway.properties","bridge":"bridge.properties",
                  "health":"health.properties"}
MATERIAL = ("truststore.password", "keystore.password")

class Refused(Exception):
    pass

def insist(ok):
    if not ok:
        raise Refused()

def match(pattern, x):
    return re.fullmatch(pattern, x, re.ASCII) is not None

def canonical(path):
    s = os.fspath(path)
    insist(match(SAFE_PATH, s) and all(n not in (".", "..") for n in s[1:].split("/")))
    return Path(s)

def trustdir(s, sticky_ok=False):
    mode = stat.S_IMODE(s.st_mode)
    insist(stat.S_ISDIR(s.st_mode) and s.st_uid in (0, UID))
    insist(not (mode & 0o022) or (sticky_ok and s.st_uid == 0 and mode & stat.S_ISVTX))

def opendir(path):
    path = canonical(path)
    fd = os.open("/", O_DIR)
    try:
        for i, part in enumerate(path.parts[1:]):
            c = os.open(part, O_DIR, dir_fd=fd)
            os.close(fd)
            fd = c
            trustdir(os.fstat(fd), i < len(path.parts)-2)
        return fd
    except BaseException:
        os.close(fd)
        raise

def readfile(path, private=False, installed=False, limit=MAX):
    path = canonical(path)
    fd = opendir(path.parent)
    try:
        with os.fdopen(os.open(path.name, O_FILE | os.O_NONBLOCK, dir_fd=fd), "rb") as f:
            s = os.fstat(f.fileno())
            mode = stat.S_IMODE(s.st_mode)
            insist(stat.S_ISREG(s.st_mode) and s.st_nlink == 1 and 0 < s.st_size <= limit)
            insist(s.st_uid in (0, UID) and not mode & 0o022)
            if private:
                insist(not mode & 0o077 and mode & 0o400)
            if installed:
                insist(mode == 0o444)
            data = f.read(limit + 1)
            insist(len(data) == s.st_size)
            return data
    finally:
        os.close(fd)

def pwd(dirfd, name, data, mode):
    fd = os.open(name, os.O_WRONLY | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW | os.O_CLOEXEC, 0o600, dir_fd=dirfd)
    with os.fdopen(fd, "wb") as f:
        f.write(data)
        f.flush()
        os.fchmod(f.fileno(), mode)
        os.fsync(f.fileno())

MARKER=b"IGS direct voting inactive stage v1\n"

def manifest():
    # The repository has one canonical build pin set; a staged tree receives its exact bytes.
    return HERE/"ARTIFACTS.sha256" if (HERE/"STAGED").exists() else HERE.parent/"gateway"/"ARTIFACTS.sha256"

def pin_list():
    result = {}
    for line in readfile(manifest()).decode("ascii").splitlines():
        digest, name = line.split("  ")
        insist(match("[0-9a-f]{64}",digest) and match(r"(?:runtime|claimants)/[A-Za-z0-9_.-]+\.jar",name) and name not in result)
        result[name] = digest
    insist(len(result) == 16)
    return result

def Verify(source, bins, release=False):
    for name, digest in bins.items():
        data = readfile(source/name, installed=release, limit=16_777_216)
        insist(hashlib.sha256(data).hexdigest() == digest)
        yield name, data

def stage(source, dest, write):
    source = canonical(source)
    dest = canonical(dest)
    insist(not dest.is_relative_to(source) and not source.is_relative_to(dest))
    parent = opendir(dest.parent)
    try:
        try:
            os.stat(dest.name,dir_fd=parent,follow_symlinks=False)
        except FileNotFoundError:
            pass
        else:
            raise Refused()
        pins = pin_list()
        payload = list(Verify(source, pins))
        tools = {"kit.py":readfile(HERE/"kit.py"),"ARTIFACTS.sha256":readfile(manifest())}
        if not write:
            return "verified 16 artifact pins; no files written and nothing enabled"
        # Reservation is atomic and cannot replace a concurrent installer or pre-existing tree.
        # Failure after reservation intentionally leaves a non-runnable directory for manual inspection.
        os.mkdir(dest.name, 0o700, dir_fd=parent)
        root = os.open(dest.name, O_DIR, dir_fd=parent)
        try:
            for group in ("runtime","claimants"):
                os.mkdir(group, 0o755, dir_fd=root)
                sub = os.open(group, O_DIR, dir_fd=root)
                try:
                    for name, data in payload:
                        d, f = name.split("/")
                        if d == group:
                            pwd(sub, f, data, 0o444)
                    os.fchmod(sub, 0o755)
                    os.fsync(sub)
                finally:
                    os.close(sub)
            for n,data in tools.items():
                pwd(root,n,data,0o444)
            pwd(root,"STAGED",MARKER,0o444)
            os.fsync(root)
            os.fchmod(root, 0o755)
            os.fsync(root)
            os.fsync(parent)
        finally:
            os.close(root)
        return "staged 16 verified artifacts; no configurations, accounts or services activated"
    finally:
        os.close(parent)

def strict_properties(path):
    result = {}
    data=readfile(path, private=True)
    insist(b"\r" not in data and data.endswith(b"\n"))
    for line in data.decode("ascii").split("\n"):
        if not line or line.startswith("#"):
            continue
        k, v = line.split("=", 1)
        insist(match(r"[A-Za-z0-9_][A-Za-z0-9_.-]{0,200}", k) and k not in result and match(VALUE, v))
        result[k] = v
    return result

def role_db(properties, prefix, credentials):
    def get(name):
        return properties[prefix+"."+name]
    endpoint = re.fullmatch(r"([A-Za-z0-9.-]+):([0-9]{1,5})/([A-Za-z0-9_]{1,64})", get("endpoint"))
    insist(endpoint is not None and 1 <= int(endpoint[2]) <= 65535)
    insist(endpoint[1] == "localhost" or private_origin(endpoint[1]))
    insist(match(IDENT, get("user")) and match(r"[A-Za-z0-9_@.!-]{18,256}", get("password")))
    leaf = canonical(get("ca"))
    insist(leaf.parent == credentials)
    readfile(leaf, private=True)
    return set(prefix+"."+n for n in ("endpoint","user","password","ca")), endpoint[3].lower(), get("user").lower()

def private_origin(raw):
    host = ipaddress.IPv4Address(raw)
    return host.is_loopback or any(host in ipaddress.IPv4Network(n) for n in ("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16"))

def bind(p):
    insist(private_origin(p["bind.host"]))
    # BridgeMain additionally insists the exact private address is assigned. The gateway
    # performs an ordinary OS bind; never silently fall back to wildcard or a second NIC.
    insist(match(r"[0-9]{1,5}",p["bind.port"]) and 1 <= int(p["bind.port"]) <= 65535)
    return {"bind.host","bind.port"}

def site_sets(p):
    fields = set()
    providers=set(); owners=set()
    for k,v in p.items():
        if k.startswith("provider."):
            name=k[len("provider."):]
            insist(match(r"[A-Za-z0-9][A-Za-z0-9._-]{0,63}", name) and name.lower()!="default")
            insist(match(r"[A-Za-z0-9_-]{24,512}",v) and v not in providers)
            providers.add(v)
            fields.add(k)
        if k.startswith("player."):
            account=k[len("player."):]
            player,realm=v.split(",")
            who=uuid.UUID(player)
            insist(match(r"[a-z0-9_]{1,32}",account) and str(who)==player and who.version==4 and who not in owners and match(SLUG,realm))
            owners.add(who)
            fields.add(k)
    insist(1 <= len(providers) <= 128 and 1 <= len(owners) <= 10_000)
    return fields

def validate_role(role, credentials, p):
    keys=set(); stores=set(); db_names=set(); db_users=set()
    def add_db(prefix):
        fields, schema, user = role_db(p,prefix,credentials)
        insist(schema not in db_names and user not in db_users)
        keys.update(fields); db_names.add(schema); db_users.add(user)
    def add_scope(k):
        insist(match(SLUG,p[k]))
        keys.add(k)
    def material(k):
        c=canonical(p[k]); insist(c.parent == credentials and c not in stores and c.name not in MATERIAL)
        readfile(c,private=True); keys.add(k); stores.add(c)
    if role == "gateway":
        keys.update(bind(p)); add_db("database"); add_scope("database.network"); insist(match(r"[a-z][a-z0-9_-]{0,31}",p["reward.key"])); keys.add("reward.key")
        insist(match(r"[0-9]{1,4}",p["reward.amount"]) and 1 <= int(p["reward.amount"]) <= 1000)
        keys.add("reward.amount"); keys.update(site_sets(p))
    elif role == "bridge":
        keys.update(bind(p)); add_db("votes"); add_scope("votes.network")
        for k in CERT_KEYS:
            material(k)
        realm_keys=sorted(k for k in p if k.startswith("realm.") and k.endswith(".certificate"))
        insist(1 <= len(realm_keys) <= 128)
        for k in realm_keys:
            realm=k.split(".")[1]
            insist(match(SLUG,realm) and k=="realm."+realm+".certificate")
            material(k); add_db("realm."+realm)
    else:
        insist(p.get("health.scope")=="votes")
        keys.add("health.scope")
        add_db("database"); add_scope("scope.expected")
    insist(keys == set(p))

def check_trusted_release(path):
    # Reject a release the service can rewrite, even when each present JAR is mode 0444.
    for leaf in (path,*path.parents,path/"runtime",path/"claimants"):
        st=leaf.stat()
        insist(not (stat.S_IMODE(st.st_mode)&0o022))
        insist(st.st_uid==0 or bool(os.statvfs(leaf).f_flag & os.ST_RDONLY))
    for n in ("STAGED","kit.py","ARTIFACTS.sha256"):
        st=(path/n).stat()
        insist(st.st_uid==0 or bool(os.statvfs(path/n).f_flag & os.ST_RDONLY))

def role_properties(role, credentials):
    credentials=canonical(credentials)
    f=opendir(credentials)
    try:
        insist(os.fstat(f).st_mode & 0o077 == 0 and os.fstat(f).st_uid in (0,UID))
    finally:
        os.close(f)
    config=credentials/CRED_BASENAMES[role]
    p=strict_properties(config)
    validate_role(role, credentials, p)
    return config, p


ROUTE_HEADER = "IGS-VOTE-BRIDGE-ROUTES 1"
# Header, logical network, ledger schema, and up to 128 maximum-length realm IDs.
MAX_ROUTE_VIEW = 10_240


def bridge_view(p):
    realms = sorted(k[len("realm."):-len(".certificate")] for k in p
                    if k.startswith("realm.") and k.endswith(".certificate"))
    return "\n".join([ROUTE_HEADER, "network " + p["votes.network"],
                      "ledger " + p["votes.endpoint"].rsplit("/", 1)[1],
                      *("realm " + r for r in realms)]) + "\n"


def read_bridge_view(path):
    raw = readfile(canonical(path), private=True, limit=MAX_ROUTE_VIEW).decode("ascii")
    lines = raw.split("\n")
    insist(5 <= len(lines) <= 132 and lines[0] == ROUTE_HEADER and lines[-1] == "")
    network = lines[1].removeprefix("network ")
    insist(match(SLUG, network) and lines[1] == "network " + network)
    ledger = lines[2].removeprefix("ledger ")
    insist(match(IDENT, ledger) and lines[2] == "ledger " + ledger)
    realms = [line.removeprefix("realm ") for line in lines[3:-1]]
    insist(all(match(SLUG, r) and line == "realm " + r for line, r in zip(lines[3:-1], realms)))
    insist(realms == sorted(set(realms)))
    return network, ledger, set(realms)


def routes(action, credentials, view):
    insist(UID != 0)
    role = "bridge" if action == "export-routes" else "gateway"
    _, p = role_properties(role, credentials)
    if role == "bridge":
        sys.stdout.write(bridge_view(p))
        return 0
    network, ledger, enrolled = read_bridge_view(view)
    if network != p["database.network"]:
        print("Route preflight: vote network identifiers differ.", file=sys.stderr)
        return 3
    if ledger != p["database.endpoint"].rsplit("/", 1)[1]:
        print("Route preflight: vote ledger schema names differ.", file=sys.stderr)
        return 3
    destinations = {v.split(",")[1] for k, v in p.items() if k.startswith("player.")}
    missing = sorted(destinations - enrolled)
    if missing:
        # Only validated realm IDs; never enumerate players, provider details or connection inputs.
        print("Route preflight: routed but not enrolled: " + ", ".join(missing), file=sys.stderr)
        return 3
    print(f"Route preflight: {len(destinations)} routed realm(s) covered by {len(enrolled)} bridge enrollment(s).")
    return 0


def command(role, release, java, credentials):
    action=role
    if role=="bridge-check": role="bridge"
    insist(UID != 0 and HERE == canonical(release))
    check_trusted_release(HERE)
    insist(readfile(HERE/"STAGED", installed=True)==MARKER)
    pins=pin_list()
    # Verify byte identity before reading credentials or opening any connection.
    for name,_data in Verify(HERE, pins, release=True):
        leaf=HERE/name
        insist(leaf.stat().st_uid==0 or bool(os.statvfs(leaf).f_flag & os.ST_RDONLY))
    java=canonical(java)
    f=opendir(java.parent)
    try:
        s=os.stat(java.name,dir_fd=f,follow_symlinks=False)
        insist(stat.S_ISREG(s.st_mode) and s.st_uid in (0, UID) and not s.st_mode & 0o022 and s.st_mode & 0o111)
        for component in (java,*java.parents):
            v=component.stat();insist(v.st_uid==0 or bool(os.statvfs(component).f_flag & os.ST_RDONLY))
    finally:
        os.close(f)
    config,p=role_properties(role, credentials)
    credentials=config.parent
    # Strip inherited Java/Python options, credential variables intended for another process,
    # TLS overrides and proxy settings. Service logs contain only fixed messages.
    env={"LANG":"C.UTF-8", "TZ":"UTC"}
    argv=[str(java),"-XX:ActiveProcessorCount=4","-Xmx256m"]
    if role == "bridge":
        for n in MATERIAL:
            value=readfile(credentials/n,private=True,limit=513).decode("ascii").removesuffix("\n")
            insist(match(r"[A-Za-z0-9_@.!-]{18,512}",value))
            env["IGS_BRIDGE_"+n.replace(".","_").upper()]=value
        insist(len(set(env[k] for k in env if k.startswith("IGS_BRIDGE_")))==2)
    if role == "health":
        cp=[str(HERE/"runtime/gateway.jar"),str(HERE/"runtime/mariadb-java-client-3.5.11.jar")]
        argv.extend(["-cp",":".join(cp),"dev.igs.recovery.HoldStatusMain",p["scope.expected"]])
        env.update(VOTE_HEALTH_ENDPOINT=p["database.endpoint"],VOTE_HEALTH_USER=p["database.user"],VOTE_HEALTH_CA=p["database.ca"])
        # Hand the credential to the existing aggregate checker on stdin, never argv or environ.
        reader,writer=os.pipe()
        try:
            with os.fdopen(writer,"wb") as pipe: pipe.write((p["database.password"]+"\n").encode("ascii"))
            os.dup2(reader,0,inheritable=True)
            os.set_inheritable(0,True)
        finally:
            if reader!=0: os.close(reader)
    else:
        cp=[str(HERE/k) for k in pins if k.startswith("runtime/")]
        main = "dev.igs.recovery."+role+(".GatewayMain" if role=="gateway" else ".BridgeMain")
        argv.extend(["-cp",":".join(cp),main]);
        if action=="bridge-check": argv.append("--check-config")
        argv.append(str(config))
    os.execve(java, argv, env)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    sub=p.add_subparsers(dest="action", required=True)
    s=sub.add_parser("stage",help="print read-only preflight unless explicitly staging into a new directory")
    s.add_argument("source"); s.add_argument("destination"); s.add_argument("--stage-inactive",action="store_true")
    r=sub.add_parser("run",help="manual foreground path for a separately authorized isolated staging site")
    r.add_argument("role",choices=["gateway","bridge","bridge-check","health"])
    r.add_argument("--release",required=True); r.add_argument("--java",required=True)
    r.add_argument("--credentials",default=os.environ.get("CREDENTIALS_DIRECTORY",""))
    r.add_argument("--reviewed-staging", action="store_true")
    for action in ("export-routes", "check-routes"):
        t=sub.add_parser(action,help="offline cross-role realm coverage; opens no socket")
        t.add_argument("--credentials", required=True)
        if action == "check-routes":
            t.add_argument("--bridge-view", required=True)
    a=p.parse_args()
    try:
        if a.action in ("export-routes", "check-routes"):
            return routes(a.action, a.credentials, getattr(a, "bridge_view", None))
        if a.action=="stage":
            print(stage(a.source,a.destination,a.stage_inactive))
        else:
            insist(a.role in ("health","bridge-check") or a.reviewed_staging)
            command(a.role,a.release,a.java,a.credentials)
    except (Refused, OSError, KeyError, ValueError, OverflowError):
        print("Operator action refused: verify exact artifacts, scopes, private paths or explicit staging review.",file=sys.stderr)
        return 2
    return 0

if __name__=="__main__":
    sys.exit(main())
