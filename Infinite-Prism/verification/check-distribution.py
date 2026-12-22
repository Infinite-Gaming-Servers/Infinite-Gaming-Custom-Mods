"""Run with Python 3.11+: check a produced Infinite Prism mod JAR, not a sources/dev JAR."""
import argparse
import hashlib
import io
import json
import os
import pathlib
import re
import shutil
import subprocess
import struct
import tomllib
import zipfile

p = argparse.ArgumentParser(description=__doc__)
p.add_argument("target", choices=("forge119", "forge120", "neoforge", "fabric"))
p.add_argument("jar", type=pathlib.Path)
a = p.parse_args()
prefix = "com/infinitegamingservers/prism/"
docs = "META-INF/infinite-prism/"
driver = "META-INF/prism-catalog/mariadb-java-client-3.5.11.jar"
forge = a.target.startswith("forge")
count = 0

def check(name, condition):
    global count
    if not condition:
        raise SystemExit("FAIL: " + name)
    count += 1
    print("PASS:", name)

def digest(data):
    return hashlib.sha256(data).hexdigest()

with zipfile.ZipFile(a.jar) as z:
    names = z.namelist()
    def read(n):
        try:
            return z.read(n)
        except KeyError:
            raise SystemExit("FAIL: missing required archive entry: " + n) from None
    check("all ZIP entries have valid CRCs", z.testzip() is None)
    check("unique, relative archive paths", len(names) == len(set(names)) and
          all(not n.startswith(("/", "\\")) and ".." not in n.split("/") and "\\" not in n for n in names))
    files = {n for n in names if not n.endswith("/")}
    classes = [n for n in files if n.endswith(".class")]
    check("only mod-owned classes at archive root", bool(classes) and all(n.startswith(prefix) for n in classes))
    major = 61 if forge else 65
    check("all class files use the target Java bytecode", all(
        read(n)[:4] == b"\xca\xfe\xba\xbe" and struct.unpack(">H", read(n)[6:8])[0] == major for n in classes))
    check("ClearLag implementation and commands are included", all(prefix + n + ".class" in files for n in
          ("ClearLag", "ClearLag$Candidate", "ClearLag$Job", "Prism$ClearLagCommands")))
    # Inspect instructions rather than grepping the class file. A remapper may
    # retain unused constant-pool entries that still have development names.
    javap = shutil.which("javap")
    if not javap and os.environ.get("JAVA_HOME"):
        java_bin = os.path.join(os.environ["JAVA_HOME"], "bin")
        javap = shutil.which("javap", path=java_bin)
    if not javap:
        raise SystemExit("A JDK with javap is required on PATH or under JAVA_HOME")
    decoded = subprocess.run([javap, "-p", "-c", "-classpath", str(a.jar),
            "com.infinitegamingservers.prism.ClearLag"], capture_output=True, text=True, check=True)
    calls = set(re.findall(r"^\s*\d+:\s+invoke\w+.*?// (?:Interface)?Method (net/minecraft/[^:]+):",
                           decoded.stdout, flags=re.MULTILINE))
    if a.target == "fabric":
        expected_calls = ("class_3218.method_27909", "class_1308.method_5805", "class_1297.method_31472")
    else:
        n = ("m_8583_", "m_6084_", "m_146870_") if forge else ("getAllEntities", "isAlive", "discard")
        expected_calls = tuple(owner+"."+method for owner, method in zip(
                ("server/level/ServerLevel", "world/entity/Mob", "world/entity/Entity"), n))
    check("actual ClearLag game method invocations use target production namespace",
          all("net/minecraft/"+c in calls for c in expected_calls))
    entry = "ForgePrism" if forge else ("NeoForgePrism" if a.target == "neoforge" else "FabricPrism")
    check("target entrypoint and read-only snow observer present", all(prefix + n + ".class" in files for n in
          (entry, "Prism", "PrismAudit", "SnowFadeAudit")))
    check("shared crop observer and its append-only writer are packaged", all(prefix+n+".class" in files for n in
          ("CropGrowthAudit","CropGrowthAudit$Sample","MariaGrowthWriter","MariaGrowthWriter$Event")))
    if a.target == "fabric":
        m = json.loads(read("fabric.mod.json"))
        check("Fabric mod ID, version and environment", (m["id"], m["version"], m["environment"]) ==
              ("infinite_prism", "1.0.0", "server"))
        check("Fabric pins compatible Minecraft/Java/loader API ranges", m["depends"] == {
              "minecraft":"~1.21.1","java":">=21","fabricloader":">=0.19.5","fabric-api":">=0.116.18"})
        configs = m["mixins"]
        check("all four Fabric server entrypoints resolve", len(set(m["entrypoints"]["server"])) == 4 and
              all(c.replace(".", "/") + ".class" in files for c in m["entrypoints"]["server"]))
    else:
        m = tomllib.loads(read("META-INF/mods.toml" if forge else "META-INF/neoforge.mods.toml").decode())
        check("loader metadata has exact mod ID/version", (m["mods"][0]["modId"],m["mods"][0]["version"]) ==
              ("infinite_prism","1.0.0"))
        expected = {"forge119":("[1.19.2,1.19.3)","forge","[43,44)"),
                    "forge120":("[1.20.1,1.20.2)","forge","[47,48)"),
                    "neoforge":("[1.21.1,1.21.2)","neoforge","[21.1.250,21.2)")}[a.target]
        deps = {d["modId"]: (d["versionRange"],d["side"]) for d in m["dependencies"]["infinite_prism"]}
        check("exact Minecraft and server-only loader dependency",deps == {"minecraft":(expected[0],"SERVER"),
              expected[1]:(expected[2],"SERVER")})
        configs = ["infinite_prism.mixins.json","infinite_prism.snowfade-loader.mixins.json","infinite_prism.crop-loader.mixins.json"]
        if forge:
            manifest = read("META-INF/MANIFEST.MF").decode().replace("\r\n ", "").replace("\n ", "")
            check("Forge manifest registers all native mixin configurations", "MixinConfigs: " + ",".join(configs) in manifest)
            core = json.loads(read(configs[0]))
            check("Forge annotation processor emitted nonempty refmap",
                  bool(json.loads(read(core["refmap"])).get("mappings")))
        else:
            check("NeoForge metadata registers all native mixin configurations", set(configs) == {c["config"] for c in m["mixins"]})
    ms = [json.loads(read(n)) for n in configs]
    check("all required server mixins resolve to native classes", all(m.get("required") and m.get("server")
          and all((m["package"]+"."+c).replace(".","/")+".class" in files for c in m["server"]) for m in ms))
    check("one unmodified pinned MariaDB Connector/J", [n for n in names if n.endswith("mariadb-java-client-3.5.11.jar")] ==
          [driver] and digest(read(driver)) == "42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4")
    with zipfile.ZipFile(io.BytesIO(read(driver))) as jdbc:
        check("nested JDBC service entry resolves", "org.mariadb.jdbc.Driver" in jdbc.read("META-INF/services/java.sql.Driver").decode()
              and "org/mariadb/jdbc/Driver.class" in jdbc.namelist())
    check("complete LGPL text packaged", digest(read(docs+"licenses/LGPL-2.1.txt")) ==
          "20e50fe7aae3e56378ebf0417d9de904f55a0e61e4df315333e632a4d3555d95")
    check("unmodified MixinExtras MIT notice packaged", digest(read(docs+"licenses/MixinExtras-MIT.txt")) ==
          "7a9004d4183dc1596d15d332618274a4f013f1c453f1e90b791d73ecc6bf6199")
    notice = read(docs+"THIRD-PARTY-NOTICES.txt").decode()
    check("component attribution and matching JDBC sources link", all(s in notice for s in
          ("MariaDB Connector/J 3.5.11","mariadb-java-client-3.5.11-sources.jar","MixinExtras Forge 0.5.3")))
    nested = {n for n in files if n.endswith(".jar")}
    if forge:
        extra = "META-INF/jarjar/mixinextras-forge-0.5.3.jar"
        j = json.loads(read("META-INF/jarjar/metadata.json"))["jars"]
        check("Forge jar-in-jar metadata and MixinExtras binary agree",len(j) == 1 and j[0]["path"] == extra and
              j[0]["version"]["artifactVersion"] == "0.5.3" and digest(read(extra)) ==
              "89d60f6bf1f29664319acfa80e777abc03fde674370af52e94a9a2e452b98833")
        nested.remove(extra)
    check("no other nested dependencies", nested == {driver})
    print(f"{count} checks passed: {a.target}; SHA-256 {digest(a.jar.read_bytes())}")
