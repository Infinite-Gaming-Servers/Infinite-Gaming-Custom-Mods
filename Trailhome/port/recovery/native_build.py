#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Build the direct Forge / NeoForge development candidates using the official stock SDK."""
import argparse
import json
import re
import subprocess
import tempfile
from pathlib import Path
from fabric_build import classfiles, cp, dump, entries, pack, pin, require

ROOT=Path(__file__).resolve().parent
REV='e214eb17c6c45ea1388e62ce09eab447f876e328'

def run():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--target',choices=['forge119','forge120','neoforge121'],required=True)
    for arg in ['source','stock','libraries','api-dir','asm','asm-commons','json-java','java-home','output']:
        ap.add_argument('--'+arg,required=True,type=lambda x:Path(x).resolve())
    for arg in ['named-game','named-loader','mapping']:
        ap.add_argument('--'+arg,type=lambda x:Path(x).resolve())
    a=ap.parse_args(); catalog=json.loads((ROOT/'native-inputs.json').read_text())
    target=catalog['targets'][a.target]; forge=target['kind']=='forge'; j=a.java_home/'bin'; release=str(target['release'])
    require(not a.output.exists(),'Refusing to overwrite an existing JAR')
    require(subprocess.check_output([j/'javac','-version'],text=True).startswith('javac 21.'),'JDK 21 required')
    require(subprocess.check_output(['git','-C',a.source,'rev-parse','HEAD'],text=True).strip()==REV,'Incorrect upstream source')
    for n,h in target['stock'].items():pin(a.stock/n,h)
    for n,h in catalog['libraries'].items():pin(a.libraries/n,h)
    for row in (ROOT/'fabric-compile-inputs.sha256').read_text().splitlines():
        h,n=row.split('  ');pin(a.api_dir/n,h)
    pin(a.asm,'ed825d10ab1399c8c0cb669e688cf0c8c82629b4c8399b58352b68e92ca10fcb')
    pin(a.asm_commons,'6d0abefb7cbf972ea16edb37ec14835372505063a45f976ab7ea889ed9497895')
    pin(a.json_java,'7dd2de1533e766e2b6c07d8194da85145ad313a167a4760050f5c9b6839604fe')
    if forge:
        for k,p in [('game',a.named_game),('loader',a.named_loader),('mapping',a.mapping)]:
            require(p is not None,'Forge requires official named SDK plus the named-to-SRG mapping')
            pin(p,target['named'][k])
    sources=[a.source/l[6:] for l in (ROOT/'01-common.patch').read_text().splitlines()
             if l.startswith('+++ b/common/src/main/java/') and l.endswith('.java')]
    adapter=a.source/'trailhome'/a.target/'src/main'
    sources+=sorted((adapter/'java').rglob('*.java'))
    stockcp=[a.stock/target['api']]+[a.stock/n for n in target['runtime']]
    if forge:
        stockcp += [a.stock/n for n in target['audit'] if any('/'+part+'/' in n for part in ('fmlcore','javafmllanguage','fmlloader','eventbus'))]
    sdk=[a.named_loader,a.named_game] if forge else [a.stock/target['loader'],a.stock/target['game']]
    libs=[a.libraries/n for n in sorted(catalog['libraries'])]; api=[a.api_dir/l.split('  ')[1] for l in (ROOT/'fabric-compile-inputs.sha256').read_text().splitlines()]
    def java(tool,*args,log=None):
        opts=['-J-Xmx450m','-J-XX:ActiveProcessorCount=2'] if tool=='javac' else ['-Xmx550m','-XX:ActiveProcessorCount=2']
        subprocess.run([j/tool,*opts,*args],check=True,stdout=log)
    with tempfile.TemporaryDirectory(prefix='trailhome-native-') as tmp:
        w=Path(tmp); cls=w/'classes'; tools=w/'tools';cls.mkdir();tools.mkdir()
        java('javac','--release',release,'-encoding','UTF-8','-classpath',cp(*sdk,*stockcp,*libs,*api),
             '-processorpath',a.api_dir/'lombok.jar','-d',cls,*sources)
        asmcp=cp(a.asm,a.asm_commons)
        java('javac','--release','17','-encoding','UTF-8','-proc:none','-cp',asmcp,'-d',tools,*sorted((ROOT/'tools').glob('*.java')))
        out={}; denied=('org/sqlite/','org/h2/','com/mysql/','org/mariadb/','org/postgresql/','com/google/gson/','org/slf4j/','com/google/common/')
        def add(n,v):
            require(n not in out or out[n]==v,'Dependency class/resource conflict: '+n)
            out[n]=v
        for name in sorted(catalog['libraries']):
            if name=='api-5.5.jar':continue  # optional upstream compile-only API
            lib=a.libraries/name
            for n,d in entries(lib.read_bytes()).items():
                if re.search(r'(^|/)(LICENSE|NOTICE|COPYING)[^/]*$',n,re.I):
                    add('META-INF/trailhome-licenses/'+lib.stem+'/'+n.replace('/','_'),d);continue
                if n.startswith(('META-INF/','org/json/',*denied)) or n in ('fabric.mod.json','module-info.class') or n.endswith('mixins.json'):continue
                if lib.name.startswith('toilet-') and (not n.startswith('net/william278/toilet/') or n.startswith('net/william278/toilet/fabric/')):continue
                add(n,d)
        for n,d in entries(a.json_java.read_bytes()).items():
            if n.startswith(('org/json/','META-INF/maven/org.json/')):add(n,d)
        out.update(classfiles(cls))
        for p in sorted((adapter/'resources').rglob('*')):
            if p.is_file():add(p.relative_to(adapter/'resources').as_posix(),p.read_bytes())
        add('META-INF/trailhome/LICENSE',(ROOT/'LICENSE').read_bytes())
        add('META-INF/trailhome/NOTICE',(ROOT/'NOTICE').read_bytes())
        add('META-INF/MANIFEST.MF',b'Manifest-Version: 1.0\r\nAutomatic-Module-Name: net.william278.trailhome\r\n\r\n')
        driver='META-INF/jarjar/mariadb-java-client-3.5.11.jar'
        add(driver,(a.api_dir/'mariadb.jar').read_bytes())
        add('META-INF/jarjar/metadata.json',dump({'jars':[{'identifier':{'group':'org.mariadb.jdbc','artifact':'mariadb-java-client'},'version':{'range':'[3.5.11]','artifactVersion':'3.5.11'},'path':driver,'isObfuscated':False}]}))
        pre=w/'pre.jar';named=w/'named.jar';pre.write_bytes(pack(out))
        java('java','-cp',cp(tools,asmcp),'RelocateCommons',pre,named)
        final=named
        if forge:
            targetjar=w/'runtime.jar'
            with (w/'remap.log').open('w') as log:
                java('java','-jar',a.stock/target['remapper'],'--input',named,'--output',targetjar,
                     '--names',a.mapping,'--threads','1','--ann-fix','--ids-fix','--src-fix','--record-fix',
                     '--lib',a.named_loader,'--lib',a.named_game,'--lib',a.stock/target['api'],log=log)
            final=targetjar
        java('java','-cp',cp(tools,a.asm),'NativeLinkAudit',final,a.stock/target['loader'],a.stock/target['game'],*[a.stock/n for n in target['audit']])
        # Strip only build-tool timestamps: canonical ordering and fixed DOS epoch for all targets.
        merged=entries(final.read_bytes())
        # ASM visitors re-emit even unrelated classes. JSON-java has no game links; preserve
        # its exact standalone bytes and remove any old-only classes or metadata after remap.
        keep=lambda n:n.startswith(('org/json/','META-INF/maven/org.json/'))
        merged={n:d for n,d in merged.items() if not keep(n)}
        merged.update({n:d for n,d in entries(a.json_java.read_bytes()).items() if keep(n)})
        data=pack(merged)
        import hashlib
        with a.output.open('xb') as output:output.write(data)
        print(hashlib.sha256(data).hexdigest(),a.output.name,flush=True)

if __name__=='__main__':run()
