"""Check the exact upstream section walk and independently run Spigot's own ordering behavior."""
import hashlib,os,subprocess,tempfile
from pathlib import Path
j=Path(os.environ['JDK21']).resolve()/'bin'
def checked(name,digest):
 f=Path(os.environ[name]).resolve()
 if hashlib.sha256(f.read_bytes()).hexdigest()!=digest:raise RuntimeError('Unexpected '+name)
 return f
u=checked('EXCELLENTCRATES_661','7ce3377f9f214c629fb4bf15fb2d5a617a4c4fa6d4988c209324a9867e2965fb')
n=checked('NIGHTCORE_2100','b2fba31ef18372657b249af634ca8c656cdce3f435c2dac1c90175401a36cc05')
s=checked('SPIGOT_API_12110','9cda5123248b7e093162dcd10ae735105ca93e62342bb75471173d1af1514e89')
def body(f,cls,sig):
 out=subprocess.check_output([j/'javap','-p','-c','-cp',f,cls],text=True)
 return out.split(sig,1)[1].split('\n\n',1)[0]
def ordered(text,*tags):
 return all(x in text for x in tags) and [text.index(x) for x in tags]==sorted(text.index(x) for x in tags)
item='su.nightexpress.excellentcrates.crate.reward.impl.ItemReward'
assert ordered(body(u,item,'protected void loadAdditional('),'FileConfig.getSection:','java/util/Set.forEach:')
assert ordered(body(u,item,'private void lambda$loadAdditional$0('),'ItemHelper.read:','java/util/List.add:')
assert ordered(body(n,'su.nightexpress.nightcore.config.FileConfig','java.util.Set<java.lang.String> getSection('),'getConfigurationSection:','iconst_0','ConfigurationSection.getKeys:')
with tempfile.TemporaryDirectory() as out:
 subprocess.run([j/'javac','-proc:none','--release','21','-cp',s,'-d',out,Path(__file__).with_name('BundleOrderProbe.java')],check=True)
 subprocess.run([j/'java','-cp',out+os.pathsep+str(s),'BundleOrderProbe'],check=True)
print('PASS pinned ExcellentCrates 6.6.1 and NightCore 2.10.0 traverse each immediate section key and append the resolved item.')
limits=subprocess.check_output([j/'javap','-p','-constants','-cp',u,'su.nightexpress.excellentcrates.util.CrateUtils'],text=True)
if 'int REWARD_ITEMS_LIMIT = 27;' not in limits: raise RuntimeError('Unexpected upstream item-reward limit')
print('PASS pinned ExcellentCrates item-reward contents limit is 27.')
