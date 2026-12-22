"""Exercise the checker against deliberate faults in copies of a valid Fabric artifact.

Usage: python3 verification/check-negative-controls.py path/to/fabric-product.jar
No supplied file is modified, and no game or database is opened.
"""
from pathlib import Path
import json
import subprocess
import sys
import tempfile
import warnings
from zipfile import ZIP_DEFLATED, ZipFile

if len(sys.argv) != 2:
    raise SystemExit(__doc__)
product = Path(sys.argv[1]).resolve()
checker = Path(__file__).with_name("check-distribution.py")

def validate(path):
    return subprocess.run([sys.executable, str(checker), "fabric", str(path)],
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)

control = validate(product)
if control.returncode:
    raise SystemExit("Input failed baseline validation:\n" + control.stdout)
with ZipFile(product) as z:
    base = {n: z.read(n) for n in z.namelist()}

prefix = "com/infinitegamingservers/prism/"
docs = "META-INF/infinite-prism/"
driver = "META-INF/prism-catalog/mariadb-java-client-3.5.11.jar"
mc = "fabric.mod.json"

def edit_json(data, key, value):
    j = json.loads(data)
    j[key] = value
    return json.dumps(j).encode()

cases = [
    ("non-mod class", {"unrelated/Other.class":base[prefix+"Prism.class"]}, "only mod-owned classes"),
    ("wrong class-file target", {prefix+"Prism.class":base[prefix+"Prism.class"][:6]+b"\x00\x3d"+
                                  base[prefix+"Prism.class"][8:]}, "target Java bytecode"),
    ("missing ClearLag command", {prefix+"Prism$ClearLagCommands.class":None}, "ClearLag implementation"),
    ("missing snow observer", {prefix+"SnowFadeAudit.class":None}, "read-only snow observer"),
    ("client-only server mod", {mc:edit_json(base[mc],"environment","client")}, "mod ID, version and environment"),
    ("wrong game dependency", {mc:edit_json(base[mc],"depends",{"minecraft":"1.19.2"})}, "Minecraft/Java/loader"),
    ("unresolved entrypoint", {mc:edit_json(base[mc],"entrypoints",{"server":["missing.Start"]})}, "entrypoints resolve"),
    ("unresolved mixin", {"infinite_prism.mixins.json":edit_json(base["infinite_prism.mixins.json"],"server",["Missing"])},
        "server mixins resolve"),
    ("changed driver bytes", {driver:base[driver]+b"x"}, "unmodified pinned MariaDB"),
    ("abbreviated LGPL", {docs+"licenses/LGPL-2.1.txt":b"LGPL"}, "complete LGPL text"),
    ("missing MIT text", {docs+"licenses/MixinExtras-MIT.txt":None}, "missing required archive entry"),
    ("no corresponding-source link", {docs+"THIRD-PARTY-NOTICES.txt":b"Missing"}, "attribution and matching JDBC sources"),
    ("extra nested archive", {"META-INF/unexpected.jar":b""}, "no other nested dependencies"),
    ("ambiguous duplicate path", {}, "unique, relative archive paths"),
]
with tempfile.TemporaryDirectory() as tmp:
    for i, (name, changes, expected) in enumerate(cases):
        candidate = Path(tmp)/f"fault-{i}.jar"
        data = dict(base)
        for n, v in changes.items():
            if v is None:
                del data[n]
            else:
                data[n] = v
        with ZipFile(candidate, "w", compression=ZIP_DEFLATED) as z:
            for n, content in data.items():
                z.writestr(n, content)
            if name == "ambiguous duplicate path":
                with warnings.catch_warnings():
                    warnings.simplefilter("ignore", UserWarning)
                    z.writestr(mc, base[mc])
        result = validate(candidate)
        if result.returncode == 0 or expected not in result.stdout:
            raise SystemExit(f"FAIL: {name} did not trigger {expected!r}:\n{result.stdout}")
        print("PASS: rejected", name)
print(f"{len(cases)} rejected fault controls and one accepted baseline")
