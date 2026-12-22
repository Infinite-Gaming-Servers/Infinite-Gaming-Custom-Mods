"""Start the detached NeoForge paid-parent inspection suite in a new private DB. GPL-3.0-only."""
import hashlib, os, secrets, subprocess, sys
from pathlib import Path
import verify

root = Path(__file__).resolve().parent


def native(run, port, temp, admin):
    schema = root / "sql/opening-save.sql"
    # Require the verbatim Fabric d938bff two-receipt schema, not a lookalike.
    data = schema.read_bytes()
    blob = b"blob "+str(len(data)).encode()+b"\0"+data
    if hashlib.sha1(blob).hexdigest() != "b4d9c11cf473b218bcbebf3f7593bc516dd7940b":
        raise ValueError("unrecognized opening schema")
    run(data.decode(),database=False)
    env=dict(os.environ,OFFER_PORT=port,OFFER_CA=str(temp/"local.crt"),OFFER_ADMIN=admin)
    for account,var in (("currency_plan","CURRENCY_WRITE"),("currency_read","CURRENCY_READ"),("paid_parent_read","PARENT_READ")):
        env[var]=secrets.token_hex(24)
        who="'"+account+"'@'127.0.0.1'"
        run("CREATE USER "+who+" IDENTIFIED BY '"+env[var]+"' REQUIRE SSL")
        tables=("copied_item_authority copied_item_terms weighted_plan crate_realm crate_world_epoch").split()
        if account in ("currency_plan","paid_parent_read"):
            tables+=["mixed_intent","slot_reservation","virtual_open_attempt"]
        if account=="paid_parent_read":
            tables+=["copied_open_hold","copied_open_receipt","copied_second_lineage"]
        for t in tables:
            run("GRANT SELECT ON igs_slot_custody_qa."+t+" TO "+who)
        others=["weight_identity","weight_catalog","gate_epoch"]
        if account=="paid_parent_read": others+=["copied_open_observed","copied_open_receipt"]
        for t in others: run("GRANT SELECT ON igs_slot_authority_qa."+t+" TO "+who)
        if account=="currency_plan":
            for t in ("copied_item_terms","weighted_plan"):run("GRANT INSERT ON igs_slot_custody_qa."+t+" TO "+who)
    p=subprocess.run([env["PROBE_JAVA"],"-Xmx420m","-XX:ActiveProcessorCount=2","-Dlog4j2.disableJmx=true","-cp",env["PROBE_CP"],
                      "dev.igs.crates.preview.PaidParentCheck",str(temp/"copied-input")],
                     cwd=temp,text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,env=env,timeout=90)
    # Do not publish launcher paths or credentials. Diagnostics contain only the exception and source frame.
    import re
    for line in p.stdout.splitlines():
        if "PASS NP" in line:print(re.sub(r"\x1b\[[0-9;]*m","",line[line.index("PASS NP"):]))
    ids=re.findall(r'PASS NP([0-9]{2}) ',p.stdout)
    if p.returncode or ids!=[f'{i:02}' for i in range(1,20)]:
        for line in p.stdout.splitlines():
            if "Exception" in line or "AssertionError" in line or "at dev.igs." in line:
                print(line.replace(admin,"<redacted>"),file=sys.stderr)
        raise RuntimeError("detached native/SQL check failed")


if __name__=="__main__":
    verify.main(Path(sys.argv[1]),root.parents[1],native)
