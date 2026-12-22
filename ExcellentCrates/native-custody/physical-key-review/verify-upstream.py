"""Check the pinned upstream sources and NightCore's typed PDC API. Does not edit or execute upstream software."""
import hashlib, pathlib, subprocess, sys

def check(x, why):
    if not x: raise SystemExit(why)

if len(sys.argv) != 4:
    raise SystemExit("usage: python3 verify-upstream.py /path/to/ExcellentCrates-source /path/to/nightcore-2.10.0.jar /path/to/javap")
base=pathlib.Path(sys.argv[1]).resolve(strict=True)
for line in pathlib.Path(__file__).with_name("UPSTREAM-BLOBS.txt").read_text().splitlines():
    expect, name=line.split("  ", 1)
    path=base.joinpath(name).resolve(strict=True)
    check(base in path.parents and path.is_file(), "Source path is outside the supplied tree")
    b=path.read_bytes()
    check(hashlib.sha1(b"blob "+str(len(b)).encode()+b"\0"+b).hexdigest()==expect, "Source changed: "+name)
print("PASS UP01 nine exact source blobs for ExcellentCrates 6.6.1")
jar=pathlib.Path(sys.argv[2]).resolve(strict=True)
check(hashlib.sha256(jar.read_bytes()).hexdigest()=="b2fba31ef18372657b249af634ca8c656cdce3f435c2dac1c90175401a36cc05", "Expected pinned NightCore")
s=subprocess.check_output([sys.argv[3], "-classpath", str(jar), "-c", "-p", "su.nightexpress.nightcore.util.PDCUtil"],text=True)
for name, sig in [("UP02", "void set(org.bukkit.persistence.PersistentDataHolder, org.bukkit.NamespacedKey, java.lang.String)"),
                  ("UP03", "java.util.Optional<java.lang.String> getString(org.bukkit.inventory.ItemStack, org.bukkit.NamespacedKey)")]:
    check(sig in s, "Pinned method not found")
    target=s.split(sig,1)[1].split("  public ",1)[0]
    check("PersistentDataType.STRING:" in target, "Expected typed string at "+sig)
    print("PASS "+name+" inspected string-typed key metadata API in pinned NightCore")
