#!/usr/bin/env python3
"""Check exact Fabric 1.21.1 stock boundaries; these static checks are not native save proof."""
import os,subprocess,zipfile
from pathlib import Path
sdk=Path(os.environ["FABRIC_SDK"])
candidate=Path(os.environ["ADMISSION_CANDIDATE"])
def dump(cls):
    return subprocess.check_output(["java","-m","jdk.jdeps/com.sun.tools.javap.Main","-p","-c",
        "-classpath",str(sdk/"server-intermediary.jar"),"net.minecraft."+cls],text=True)
def body(blob,signature):
    return blob.split(signature,1)[1].split("\n\n",1)[0]
def check(t,ok):
    if not ok: raise Exception(t)
    print("PASS W "+t)
pm=dump("class_3324")
h=dump("class_29")
save=body(pm,"protected void method_14577(net.minecraft.class_3222);")
all_players=body(pm,"public void method_14617();")
read=body(pm,"public java.util.Optional<net.minecraft.class_2487> method_14600(net.minecraft.class_3222);")
stock=body(h,"public void method_262(net.minecraft.class_1657);")
check("ordinary stock saveAll uses native player list and exact savePlayerData descriptor", "field_14351:Ljava/util/List;" in all_players and "method_14577:(Lnet/minecraft/class_3222;)V" in all_players)
check("current UUID registry and player list are separate native containers", "field_14354:Ljava/util/Map;" in body(pm,"method_14602(java.util.UUID);") and "field_14351:Ljava/util/List;" in body(pm,"method_14571();"))
check("canonical saver owns exact PlayerSaveHandler instance; detached fixture stock call reaches it without auth override", "field_14358:Lnet/minecraft/class_29;" in save and "class_29.method_262:(Lnet/minecraft/class_1657;)V" in save)
check("native readback is actual PlayerManager load through the same underlying save handler", "field_14358:Lnet/minecraft/class_29;" in read)
ordered=("class_1657.method_5647:", "createTempFile", "class_2507.method_30614:", "class_156.method_30626:")
check("stock canonical save serializes native player then compresses temp before rotation", all(k in stock for k in ordered) and [stock.index(k) for k in ordered]==sorted(stock.index(k) for k in ordered))
check("stock handler catches Exception and returns void so no bare invocation can acknowledge durability", "Class java/lang/Exception" in stock and "Failed to save player data" in stock and "return" in stock)
with zipfile.ZipFile(candidate) as z:
    files=z.namelist()
    check("separately pinned inactive candidate contains neither synthetic custody code nor GameTest resources", not any(any(x in n for x in ("StockCustody","SyntheticOwner","MixedFreeze","CopiedSaveCheck","WeightedOpeningGameTest","native-timer.qa")) for n in files))
    check("separately pinned inactive candidate has no Fabric GameTest entrypoint", b"fabric-gametest" not in z.read("fabric.mod.json"))
mix=Path("src/dev/igs/recovery/mixin/SyntheticWriteFence.java").read_text()
check("test-only save HEAD passes the actual native handler identity to a cancellable guard", 'method_262(Lnet/minecraft/class_1657;)V' in mix and 'cancellable=true' in mix and 'denyWrite((class_29)(Object)this,p)' in mix)
runtime=Path("src/dev/igs/recovery/StockCustody.java").read_text()
flags=Path("src/dev/igs/recovery/SyntheticOwner.java").read_text()
check("no fake login or connection assignment in source; exact template confines synthetic holder to native GameTest", not any(x in runtime for x in ("method_14570(", "field_13987=", "onPlayerConnect","method_3744(")) and "p.field_13987==null" in flags and "s.getClass()==class_6306.class" in flags)
head=runtime.split("static boolean permitHead(class_29 handler,class_1657 p){",1)[1].split("static boolean tryRelease",1)[0]
check("native stock hook does not execute JDBC and pins whole native bytes to its exact hold", all(k not in head for k in ("DataSource","Connection","executeQuery","executeUpdate")) and "NativeMixedWitness.exact" in head and "memory(c.s,c.fresh)" in head)
