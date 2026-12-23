#!/usr/bin/env python3
import hashlib,json,sys,tomllib,zipfile
from pathlib import Path
def ck(title,flag):
    if not flag: raise RuntimeError(title)
    print("PASS A "+title)
with zipfile.ZipFile(sys.argv[1]) as z:
    names=z.namelist()
    m=tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode())
    ck("one only stock NeoForge mod id and exact singleton FML metadata",m["modLoader"]=="javafml" and m["loaderVersion"]=="[4.0.44]" and
       [x["modId"] for x in m["mods"]]==["igs_crates"])
    ck("required exact Minecraft and NeoForge dependency scope and legacy duplicate preview competitor explicitly incompatible",
       [(x["modId"],x["type"],x["versionRange"],x["side"]) for x in m["dependencies"]["igs_crates"]]==
       [("neoforge","required","[21.1.250]","SERVER"),("minecraft","required","[1.21.1]","SERVER"),
       ("igs_excellentcrates_preview","incompatible","[0.0.0-qualification]","SERVER")])
    classes=[n for n in names if n.endswith(".class")]
    data=b"\n".join(z.read(n) for n in classes)
    owner="dev/igs/crates/CratesServerModule.class"
    ck("server annotation and sole NeoForge command/lifecycle listener owner",
        [n for n in classes if b'net/neoforged/neoforge/event/RegisterCommandsEvent' in z.read(n)]==[owner]
        and [n for n in classes if b'net/neoforged/neoforge/event/server/ServerStartedEvent' in z.read(n)]==[owner]
        and b'DEDICATED_SERVER' in z.read(owner))
    ck("unmodified single nested YAML Engine exact archive; no flattened third party classes",
        [n for n in names if n.endswith(".jar")]==["META-INF/jarjar/snakeyaml-engine-2.10.jar"]
        and hashlib.sha256(z.read("META-INF/jarjar/snakeyaml-engine-2.10.jar")).hexdigest()=="c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37"
        and not any(n.startswith("org/") for n in names))
    meta=json.loads(z.read("META-INF/jarjar/metadata.json"))["jars"]
    ck("exact Jar-in-Jar coordinate and GPL notice",len(meta)==1 and meta[0]["identifier"]=={"group":"org.snakeyaml","artifact":"snakeyaml-engine"}
       and meta[0]["version"]=={"range":"[2.10]","artifactVersion":"2.10"} and "COPYING" in names)
    ck("no Fabric loader descriptor, fixtures, native test classes, gameplay mixins, or operational data",
       all(not any(bit in n.lower() for bit in ("fabric.mod","fixture","test","mixin","world","eula",".sql",".weights","dev/igs/recovery")) for n in names))
    browser_data=b"".join(z.read(n) for n in classes if not n.startswith(("dev/igs/crates/preview/KeyCommands", "dev/igs/crates/preview/KeyLedger", "dev/igs/crates/preview/OpeningLedger")))
    ck("only key and opening ledger service classes may reference JDBC", all(bit not in browser_data for bit in (b'jdbc:',b'java/sql',b'javax/sql',b'password')))
    ck("only the server entrypoint registers login receipt recovery",
       [n for n in classes if b'PlayerLoggedInEvent' in z.read(n)] == [owner] and b'recover' in z.read(owner))
    ck("no active native writer, authentication override or evidence provider registration",
       all(bit not in data for bit in (b'PlayerDataStorage',
           b'PlayerInteractEvent',b'firePlayerSavingEvent',b'getDeclaredField',b'Unsafe',b'Runtime.halt')))
    ck("server package contains no authority/site implementation: only protected shape contract and pure declared odds/timers",
       'dev/igs/crates/policy/ProtectedSaveVerification.class' in names and
       'dev/igs/crates/policy/RewardBuckets.class' in names and 'dev/igs/crates/policy/ConfiguredWeights.class' not in names and
       'dev/igs/crates/policy/OpeningTiming.class' in names)
for src,terms in [
 ('CratesServerModule.java',('CommandSelection.DEDICATED','EventPriority.LOWEST','LaunchGuard.require')),
 ('admission/NeoStartup.java',('ProtectedSaveVerification.unavailable()', 'Protected save verification:')),
 ('admission/StartGate.java',('NEOFORGE_STOCK_SAVE_REQUIRES_CONNECTION','NEOFORGE_SAVING_EVENT_NOT_DURABLE','SOURCE_PROOF_UNVERIFIED','EXTERNAL_WRITER_LIMITS_UNVERIFIED')),
 ('preview/NeoPreview.java',('if(root!=null)return false','currentStaff','retained(catalogue(),row)'))
]:
    ck("source verifies explicit safe boundary "+src,all(x in (Path('src/dev/igs/crates')/src).read_text() for x in terms))
