"""Repeat-opening compatibility check, GPL-3.0-only. Disposable loopback-only MariaDB with verified TLS."""
import argparse
import socket
import hashlib
import os
import re
import secrets
import subprocess
import tempfile
import time
from pathlib import Path

PIN = "23d1d333be984acd6991140c77dddb47b0cca4ab0bdc5f802612b992d15101b5"
SCHEMAS = {
    "forge119-mixed/sql/baseline-install-keys.sql": "b35fc208725dd8ef6b39a2dc07a20b406967ddab2ccb1f4627013fb19714a395",
    "forge119-mixed/sql/baseline-virtual-open-lab.sql": "2a281a024ed365041ba6926d28a95fc729faf5546dfc8f8d514991d4e2df5d19",
    "forge119-mixed/sql/slot-proof.sql": "78229412a00333db60f4d5e33c9ef145dfd7842de4a118194224f668e19035c7",
    "forge119-mixed/sql/mixed-custody.sql": "d7b67dc4c63fd344217e4679c64d7f13df92ac5efcb31866b7a6ac659db920cf",
    "item-currency/sql/item-cost.sql": "0a98e43cc3165fc4d00ca4e61f65671cf036386fac0c259f5949295f2d2bc5c6",
}


def pinned(path, expected):
    if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise RuntimeError("unexpected input: " + path.name)


def tests(run):
    n = 0
    def check(title, value):
        nonlocal n
        if not value:
            raise AssertionError(title)
        n += 1
        print(f"PASS RC{n:02}: {title}")
    def refused(title, sql, errno, user="qa_hold"):
        code, _, err = run(sql, user, tolerate=True)
        check(title, code != 0 and re.search(r"\bERROR " + str(errno) + r"\b", err))
    def only(sql, user="qa_hold"):
        return run(sql, user)[1]

    # Deliberately synthetic opaque field values. They are NOT valid application
    # warrants. No observation, admission, or terminal receipt is manufactured.
    b = lambda x, length: "UNHEX('" + f"{x:02x}" * length + "')"
    def plan(attempt, owner, generation, bound, pin="'fixture-virtual'"):
        return f"INSERT INTO weighted_plan VALUES({b(attempt,16)},{b(owner,16)},{generation},{b(60,32)},{pin},{b(bound,32)})"
    def terms(attempt, owner, bound, amount=3):
        return ("INSERT INTO copied_item_terms VALUES("
                f"{b(attempt,16)},{b(owner,16)},{b(bound,32)},'gold','igs_coin','minecraft:iron_ingot',{amount},{b(7,32)},"
                f"'gem','alpha','minecraft:diamond',4,5,{b(8,32)},{b(9,32)})")
    def history():
        return only("SELECT HEX(attempt),HEX(owner),generation,HEX(scope_hash),HEX(pin),HEX(binding) FROM weighted_plan ORDER BY attempt")
    actual = only("SELECT CONCAT_WS(':',VERSION(),@@FOREIGN_KEY_CHECKS+0,(SELECT ENGINE FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='weighted_plan'))")
    check("InnoDB and FK checks active in an actual private MariaDB 11.8.9: "+actual,
          actual.startswith("11.8.9-") and actual.endswith(":1:InnoDB"))
    check("fixture writer session uses negotiated TLS", bool(only("SHOW SESSION STATUS LIKE 'Ssl_cipher'").partition("\t")[2]))
    check("new synthetic virtual plan writes one first-generation row",
          only(plan(1,41,1,11) + "; SELECT ROW_COUNT()") == "1")
    original = history()
    refused("second virtual attempt for the same owner cannot claim generation one", plan(2,41,1,12), 1062)
    refused("alternative price cannot claim the same owner's used generation", plan(3,41,1,13,"'ITEM_CURRENCY_V1:fixture'"),1062)
    refused("reusing the attempt for another owner cannot claim its identity",plan(1,43,1,14),1062)
    check("other synthetic owner can use generation one independently",
          only(plan(4,42,1,14,"'ITEM_CURRENCY_V1:fixture'")+"; SELECT ROW_COUNT()")=="1")
    check("matching owner, attempt and immutable plan binding admit typed item terms",
          only(terms(4,42,14)+"; SELECT ROW_COUNT()")=="1")
    stable = history()
    refused("foreign owner cannot attach terms to the held virtual plan", terms(1,42,11),1452)
    refused("different binding cannot attach terms to the held virtual plan",terms(1,41,19),1452)
    refused("existing typed terms cannot be inserted again under the same attempt",terms(4,42,14),1062)
    # Show why incrementing generation in the adapter is not a safe implementation.
    # The same isolated writer transaction sees its own diagnostic row; rollback is mandatory.
    check("DDL by itself accepts a generation jump with zero receipt evidence (ROLLED BACK)",
          only("START TRANSACTION;"+plan(8,41,9,18)+"; SELECT CONCAT((SELECT COUNT(*) FROM weighted_plan WHERE generation=9),':',(SELECT COUNT(*) FROM mixed_receipt)); ROLLBACK")=="1:0")
    check("rolling back the diagnostic append preserves all prior immutable plan bytes",history()==stable)
    refused("plan writer cannot edit an old binding", "UPDATE weighted_plan SET binding="+b(99,32)+" WHERE attempt="+b(1,16),1142)
    refused("plan writer cannot delete old plans to re-use generation one","DELETE FROM weighted_plan WHERE attempt="+b(1,16),1142)
    refused("plan writer cannot manufacture a native authority admission","INSERT INTO igs_slot_authority_qa.mixed_admit VALUES("+b(1,16)+","+b(11,32)+")",1142)
    refused("plan writer cannot manufacture a gameplay receipt","INSERT INTO mixed_receipt VALUES("+",".join([b(1,16),b(11,32),b(12,32),b(13,32),"1","0"])+")",1142)
    refused("plan writer cannot manufacture the independent mirrored receipt","INSERT INTO igs_slot_authority_qa.mixed_receipt VALUES("+",".join([b(1,16),b(11,32),b(12,32),b(13,32),"1","0"])+")",1142)
    refused("native observed save pair cannot reference an unreserved held-only plan",
            "INSERT INTO igs_slot_authority_qa.mixed_observed VALUES("+",".join([b(1,16),b(11,32),b(12,32),b(13,32)])+")",1452,None)
    check("typed terms and positive raw key balance do not create a debit, reservation, vote, intent, admission, observed save or either receipt",
          only("SELECT CONCAT_WS(':',(SELECT COUNT(*) FROM copied_item_terms),(SELECT SUM(quantity) FROM virtual_key_balance),"
               "(SELECT COUNT(*) FROM slot_reservation),(SELECT COUNT(*) FROM vote_key_receipt),(SELECT COUNT(*) FROM mixed_intent),"
               "(SELECT COUNT(*) FROM igs_slot_authority_qa.mixed_admit),(SELECT COUNT(*) FROM igs_slot_authority_qa.mixed_observed),"
               "(SELECT COUNT(*) FROM mixed_receipt),(SELECT COUNT(*) FROM igs_slot_authority_qa.mixed_receipt))")=="1:2:0:0:0:0:0:0:0")
    check("old virtual pin, attempt, scope and binding remain byte-identical after the entire matrix", history().splitlines()[0] == original)
    print(f"{n} SQL checks; neither native settlement nor repeat opening is qualified.")


def main(kit, custody, extension=None):
    kit = kit.resolve()
    custody = custody.resolve()
    server = kit / "usr/sbin/mariadbd"
    pinned(server, PIN)
    for name, sha in SCHEMAS.items():
        pinned(custody/name, sha)
    if os.readlink("/proc/self/ns/net") == os.environ.get("OUTSIDE_NET_NS", "") or not os.environ.get("OUTSIDE_NET_NS"):
        raise RuntimeError("a new loopback-only network namespace is required")
    interfaces = [line.split(":")[0].strip() for line in Path("/proc/self/net/dev").read_text().splitlines()[2:]]
    mapping = [line.split() for line in Path("/proc/self/uid_map").read_text().splitlines()]
    if interfaces != ["lo"] or os.getuid() != 0 or len(mapping) != 1 or mapping[0][0] != "0" or mapping[0][1] == "0" or mapping[0][2] != "1":
        raise RuntimeError("requires a root-mapped non-root user and no external interface")
    loop=custody/"forge119-mixed/loopback.py"
    pinned(loop,"8c9efa7ab83c11dede52ed9c4be1764c2ba56a2a874d1a1c4044bff5d241e3bd")
    subprocess.run(["python3",str(loop)],check=True)
    with socket.socket(socket.AF_INET) as s:
        s.bind(("127.0.0.1",0)); port=str(s.getsockname()[1])
    token = secrets.token_hex(24)
    admin = secrets.token_hex(24)
    env = {"PATH": str(kit/"usr/bin")+":/usr/bin:/bin", "LC_ALL":"C",
           "LD_LIBRARY_PATH":str(kit/"usr/lib/x86_64-linux-gnu")}
    # The caller cannot supply a host, port or existing data directory.
    with tempfile.TemporaryDirectory(prefix="igs-repeat-") as tmp:
        t = Path(tmp); data = t/"data"; env["HOME"] = tmp
        init = t/"qa-init.sql"
        init.write_text("CREATE USER 'qa_admin'@'127.0.0.1' IDENTIFIED BY '"+admin+"' REQUIRE SSL;\n"
                        "GRANT ALL PRIVILEGES ON *.* TO 'qa_admin'@'127.0.0.1' WITH GRANT OPTION;\n")
        init.chmod(0o600)
        subprocess.run(["openssl","req","-x509","-newkey","rsa:2048","-nodes","-days","1","-subj","/CN=localhost",
                        "-addext","subjectAltName=DNS:localhost","-keyout",str(t/"local.key"),"-out",str(t/"local.crt")],
                       check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        setup = [str(kit/"usr/bin/mariadb-install-db"), "--no-defaults", "--user=root", "--basedir="+str(kit/"usr"), "--datadir="+str(data),
                 "--auth-root-authentication-method=socket","--skip-test-db", "--skip-name-resolve"]
        with (t/"daemon.log").open("wb") as log:
            init_result=subprocess.run(setup,stdout=log,stderr=log,env=env,cwd=t,timeout=90)
            if init_result.returncode:
                lines=[s.replace(admin,"<redacted>") for s in (t/"daemon.log").read_text(errors="replace").splitlines() if re.search(r"ERROR|unknown option|Permission denied",s,re.I)]
                raise RuntimeError("fresh database initialization failed: "+"; ".join(lines[:6]))
            process = subprocess.Popen([str(server),"--no-defaults","--basedir="+str(kit/"usr"),"--datadir="+str(data),
                "--socket=","--init-file="+str(init),"--pid-file="+str(t/"daemon.pid"),"--user=root","--bind-address=127.0.0.1","--port="+port,"--skip-name-resolve",
                "--ssl-key="+str(t/"local.key"),"--ssl-cert="+str(t/"local.crt"),"--ssl-ca="+str(t/"local.crt"),"--require-secure-transport=ON",
                "--innodb-buffer-pool-size=32M","--innodb-use-native-aio=0"],stdout=log,stderr=log,env=env,cwd=t)
            try:
                def run(sql, who=None, tolerate=False, database=True):
                    cmd = [str(kit/"usr/bin/mariadb"), "--no-defaults","--protocol=tcp","--host=localhost","--port="+port,"--ssl-verify-server-cert","--ssl-ca="+str(t/"local.crt"),
                           "--user="+(who or "qa_admin"),"--batch","--skip-column-names","--raw"]
                    if database: cmd.append("igs_slot_custody_qa")
                    p = subprocess.run(cmd,input=sql,text=True,capture_output=True,timeout=10,
                                       cwd=custody/"forge119-mixed",env=dict(env,MYSQL_PWD=admin if who is None else token))
                    if p.returncode and not tolerate:
                        # Avoid echoing the SQL/password if a fixture grant failed.
                        raise RuntimeError("MariaDB fixture command failed: "+(re.search(r"ERROR \d+",p.stderr).group() if re.search(r"ERROR \d+",p.stderr) else "client"))
                    return p.returncode,p.stdout.strip(),p.stderr
                for _ in range(200):
                    if process.poll() is not None:
                        diagnostic = [line for line in (t/"daemon.log").read_text(errors="replace").splitlines() if "[ERROR]" in line]
                        raise RuntimeError("disposable MariaDB failed to start: "+"; ".join(diagnostic[-4:]))
                    if run("SELECT 1",tolerate=True,database=False)[0]==0: break
                    time.sleep(.1)
                else: raise RuntimeError("TLS startup timed out")
                for path in ("forge119-mixed/sql/slot-proof.sql","forge119-mixed/sql/mixed-custody.sql","item-currency/sql/item-cost.sql"):
                    run((custody/path).read_text(),database=False)
                run("CREATE USER 'qa_hold'@'127.0.0.1' IDENTIFIED BY '"+token+"' REQUIRE SSL; "
                    "GRANT SELECT ON igs_slot_custody_qa.* TO 'qa_hold'@'127.0.0.1'; "
                    "GRANT SELECT ON igs_slot_authority_qa.* TO 'qa_hold'@'127.0.0.1'; "
                    "GRANT INSERT ON igs_slot_custody_qa.weighted_plan TO 'qa_hold'@'127.0.0.1'; "
                    "GRANT INSERT ON igs_slot_custody_qa.copied_item_terms TO 'qa_hold'@'127.0.0.1'; "
                    "INSERT INTO virtual_key_balance VALUES(UNHEX(REPEAT('29',16)),'normal',2)")
                if extension is None:
                    tests(run)
                else:
                    extension(run, port, t, admin)
            finally:
                process.terminate()
                try: process.wait(20)
                except subprocess.TimeoutExpired:
                    process.kill(); process.wait()


if __name__ == "__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kit",type=Path,required=True,help="pinned, extracted Debian MariaDB 11.8.9 toolkit root")
    parser.add_argument("--custody",type=Path,default=Path(__file__).resolve().parents[2])
    main(**vars(parser.parse_args()))
