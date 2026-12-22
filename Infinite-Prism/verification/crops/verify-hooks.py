"""Check the packaged hooks against the real patched-and-base server JARs. No game is launched."""
from argparse import ArgumentParser
import json, os, re, subprocess
from zipfile import ZipFile
p = ArgumentParser(description=__doc__)
p.add_argument("loader",choices=("forge119","forge120","neoforge"));p.add_argument("mod");p.add_argument("server_patch");p.add_argument("server_base");p.add_argument("--javap",default="javap")
a=p.parse_args(); neo=a.loader=="neoforge";base="com/infinitegamingservers/prism/"
def check(s,b):
    if not b: raise SystemExit("FAIL: "+s)
    print("PASS:",s)
def decode(cls,cp):
    return subprocess.check_output([a.javap,"-p","-c","-s","-classpath",cp,cls],text=True)
def method(text,name):
    found=re.findall(r"^  (?:public|private|protected) [^\n{]* "+re.escape(name)+r"\([^\n]*\);\n(.*?)(?=^  \S|^})",text,re.M|re.S)
    if len(found)!=1: raise ValueError("missing or ambiguous method: "+name)
    return found[0]
cp=os.pathsep.join((a.server_patch,a.server_base))
sched=method(decode("net.minecraft.server.level.ServerLevel",cp),"tickChunk" if neo else "m_8714_")
crop=method(decode("net.minecraft.world.level.block.CropBlock",cp),"randomTick" if neo else "m_213898_")
tick="randomTick" if neo else "m_222972_"
setter="setBlock" if neo else "m_7731_"
check("exactly one real scheduler to selected BlockState invocation",sched.count("BlockState."+tick+":(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V")==1)
needle="ServerLevel."+setter+":(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"
check("exactly one native CropBlock age setter",crop.count(needle)==1)
pre="canCropGrow" if neo else "onCropsGrowPre"
post="fireCropGrowPost" if neo else "onCropsGrowPost"
check("loader growth veto before setter and completed hook after",0<=crop.find(pre)<crop.index(needle)<crop.find(post))
with ZipFile(a.mod) as z:
    js=json.loads(z.read("infinite_prism.crop-loader.mixins.json"))
    check("required server crop hook only",js["required"] and js["server"]==["LoaderCropCommitMixin"] and js["injectors"]["defaultRequire"]==1)
    cfg=(z.read("META-INF/neoforge.mods.toml") if neo else z.read("META-INF/MANIFEST.MF").replace(b"\r\n ",b"").replace(b"\n ",b""))
    check("actual loader metadata registers the crop hook",b"infinite_prism.crop-loader.mixins.json" in cfg)
    data=z.read(base+"MariaGrowthWriter.class")
    check("opt-in TLS writer targets only natural crop table",all(v in data for v in
          (b"infiniteprism.growthAudit.mode",b"verified-tls",b"prism_crop_growth_v1",b"old_age",b"new_age")) and b"actor_uuid" not in data)
    check("no extra observer event families",set(json.loads(z.read("infinite_prism.snowfade-loader.mixins.json"))["server"])==
          {"LoaderSnowFadeSelectionMixin","LoaderSnowFadeResultMixin"})
mix="com.infinitegamingservers.prism.mixin."
selector=decode(mix+"LoaderSnowFadeSelectionMixin",a.mod)
commit=decode(mix+"LoaderCropCommitMixin",a.mod)
check("shared scheduler brackets original growth callback",0<=selector.find("CropGrowthAudit.startTick:")<selector.find("Operation.call:")<selector.find("CropGrowthAudit.endTick:"))
check("shared scheduler retains original snow observation",0<=selector.find("SnowFadeAudit.selected:")<selector.find("Operation.call:")<selector.find("SnowFadeAudit.ended:"))
check("one untouched original crop setter bracketed by before/after",commit.count("Operation.call:")==1 and 0<=commit.find("CropGrowthAudit.beforeWrite:")<commit.find("Operation.call:")<commit.find("CropGrowthAudit.afterWrite:"))
