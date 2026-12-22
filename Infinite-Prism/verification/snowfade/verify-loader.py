"""Detached package and real SDK ABI checks. These do not start a Minecraft game."""
from argparse import ArgumentParser
from pathlib import Path
from hashlib import sha256
from zipfile import ZipFile
import json,os,re,subprocess,struct
ap=ArgumentParser(description=__doc__); ap.add_argument('loader',choices=('forge119','forge120','neo121'))
ap.add_argument('mod',type=Path);ap.add_argument('server_patch',type=Path);ap.add_argument('server_base',type=Path);ap.add_argument('--javap',default='javap')
a=ap.parse_args(); neo=a.loader=='neo121';target_version=65 if neo else 61
base='com/infinitegamingservers/prism/';config='infinite_prism.snowfade-loader.mixins.json'
def yes(n,x):
    if not x:raise ValueError(n)
    print('PASS',n)
def javap(name):
    return subprocess.check_output([a.javap,'-p','-c','-s','-classpath',os.pathsep.join(map(str,[a.server_patch,a.server_base])),name],text=True)
def method(text,n):
    pat=r'^  (?:public|private|protected) [^\n{]* '+re.escape(n)+r'\([^\n]*\);\n    descriptor: [^\n]+\n    Code:\n(.*?)(?=\n  (?:public|private|protected) |\Z)'
    m=re.findall(pat,text,re.M|re.S)
    if len(m)!=1:raise ValueError('expected exactly one '+n+' method')
    return m[0]
with ZipFile(a.mod) as z:
    files=set(z.namelist())
    yes('archive integrity and no duplicate paths',len(files)==len(z.namelist()) and z.testzip() is None)
    js=json.loads(z.read(config))
    yes('exact two required native observer hooks',js['required'] and js['injectors']['defaultRequire']==1 and set(js['server'])=={'LoaderSnowFadeSelectionMixin','LoaderSnowFadeResultMixin'})
    names=[base+x+'.class' for x in ['SnowFadeAudit','SnowFadeAudit$Sample','MariaSnowWriter','MariaSnowWriter$Event','mixin/LoaderSnowFadeSelectionMixin','mixin/LoaderSnowFadeResultMixin']]
    yes('six native observer/sink classes of expected Java version',all(struct.unpack_from('>H',z.read(n),6)[0]==target_version for n in names))
    yes('ClearLag, configuration and protected-entity logic preserved',all(base+n+'.class' in files for n in ['ClearLag','CleanupConfig','PokemonCleanup']))
    m=z.read('META-INF/neoforge.mods.toml' if neo else 'META-INF/MANIFEST.MF').decode().replace('\r\n ','')
    yes('shipped loader metadata declares activity mixin configuration',config in m)
    ds=[n for n in files if n.endswith('mariadb-java-client-3.5.11.jar')]
    yes('unmodified single nested MariaDB Connector/J',len(ds)==1 and sha256(z.read(ds[0])).hexdigest()=='42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4')
    yes('no flattened JDBC or game classes',not any(n.startswith(('org/mariadb/jdbc/','net/minecraft/')) for n in files))
    writer=z.read(base+'MariaSnowWriter.class')
    yes('separate opt-in mode and snow-melt schema',all(s in writer for s in (b'verified-tls',b'infiniteprism.snowFade.mode',b'prism_snow_fade_v1',b'layers_before')) and b'actor_uuid' not in writer)
    selectors=z.read(base+'mixin/LoaderSnowFadeSelectionMixin.class');result=z.read(base+'mixin/LoaderSnowFadeResultMixin.class')
    yes('both native namespace selector alternatives packaged',all(s in selectors for s in (b'tickChunk(',b'm_8714_(',b';randomTick(',b';m_222972_(')) and all(s in result for s in (b'randomTick(',b'm_213898_(',b';removeBlock(',b';m_7471_(')))
    yes('both wrappers bracket, do not replace, original operation',all(b'com/llamalad7/mixinextras/injector/wrapoperation/Operation' in m and b'call' in m for m in (selectors,result)))
server=method(javap('net.minecraft.server.level.ServerLevel'),'tickChunk' if neo else 'm_8714_')
snow=method(javap('net.minecraft.world.level.block.SnowLayerBlock'),'randomTick' if neo else 'm_213898_')
x='randomTick' if neo else 'm_222972_';y='removeBlock' if neo else 'm_7471_'
needle='// Method net/minecraft/world/level/block/state/BlockState.'+x+':(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V'
yes('exact one native random-scheduler call with full descriptor',server.count(needle)==1)
q='// Method net/minecraft/server/level/ServerLevel.'+y+':(Lnet/minecraft/core/BlockPos;Z)Z'
yes('exact one native layer-removal call with boolean result',snow.count(q)==1)
yes('light threshold dominates the original setter and not-moved flag',re.search(r'bipush\s+11.*?if_icmple.*?iconst_0\n[^\n]*'+re.escape(q),snow,re.S))
