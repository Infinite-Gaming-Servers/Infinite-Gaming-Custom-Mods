#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Offline build of the private-qualification Fabric candidate; no previous Trailhome jar."""
import argparse
import hashlib
import io
import json
import os
import subprocess
import tempfile
import zipfile
from pathlib import Path

UPSTREAM = 'e214eb17c6c45ea1388e62ce09eab447f876e328'
COMMON = 'META-INF/jars/HuskHomes-Common-4.11.2.jar'
DESERT = 'META-INF/jars/desertwell-2.0.8.jar'
OLD = 'META-INF/jars/mariadb-java-client-3.5.3.jar'
NEW = 'META-INF/jars/mariadb-java-client-3.5.11.jar'
EXCLUDE = {'META-INF/jars/' + name for name in ('h2-2.3.232.jar','mysql-connector-j-9.3.0.jar','sqlite-jdbc-3.53.1.0.jar')}
PKG = 'net/william278/huskhomes/'
HOST = PKG + 'FabricHuskHomes.class'
ACTOR = PKG + 'user/FabricUser.class'
PINS = {
    'upstream_jar': '8a5db4af710852fa8d17b411ca0fcc432e6e2b781360b2e9be8c62e996065270',
    'game': 'fb64caa3401fb97c583bb7f07fa36f4ed6e5315d28c8aa16072097848f74920a',
    'asm': 'ed825d10ab1399c8c0cb669e688cf0c8c82629b4c8399b58352b68e92ca10fcb',
    'json_java': '7dd2de1533e766e2b6c07d8194da85145ad313a167a4760050f5c9b6839604fe',
}

def require(ok, why):
    if not ok:
        raise ValueError(why)

def pin(path, digest):
    require(hashlib.sha256(path.read_bytes()).hexdigest() == digest, 'Digest mismatch: ' + path.name)

def entries(data):
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        ns=z.namelist()
        require(len(set(ns))==len(ns), 'Duplicate ZIP members')
        return {n:z.read(n) for n in sorted(ns) if not n.endswith('/')}

def pack(items):
    b=io.BytesIO()
    with zipfile.ZipFile(b,'w') as z:
        for name,data in sorted(items.items()):
            z.writestr(zipfile.ZipInfo(name),data,compress_type=zipfile.ZIP_DEFLATED,compresslevel=6)
    return b.getvalue()

def dump(obj):
    return (json.dumps(obj,sort_keys=True,separators=(',',':'))+'\n').encode()

def classfiles(directory):
    return {p.relative_to(directory).as_posix():p.read_bytes() for p in sorted(directory.rglob('*.class'))}

def cp(*paths):
    return os.pathsep.join(map(str,paths))

def write_under(directory,name,data):
    path=directory/name
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(data)
    return path

def main():
    ap=argparse.ArgumentParser(description=__doc__)
    for arg in ['source','upstream-jar','api-dir','game','asm','json-java','java-home','output']:
        ap.add_argument('--'+arg,required=True,type=lambda x:Path(x).resolve())
    a=ap.parse_args()
    require(not a.output.exists(),'Refusing to overwrite output')
    here=Path(__file__).resolve().parent
    require(subprocess.check_output(['git','-C',str(a.source),'rev-parse','HEAD'],text=True).strip()==UPSTREAM,'Incorrect upstream revision')
    for key,digest in PINS.items(): pin(getattr(a,key),digest)
    api=[]
    for line in (here/'fabric-compile-inputs.sha256').read_text().splitlines():
        digest,name=line.split('  ')
        require(Path(name).name==name and name.endswith('.jar'),'Invalid compile catalog')
        item=a.api_dir/name; pin(item,digest); api.append(item)
    require(len(api)==len(set(api))==9,'Incomplete compile input catalog')
    source_paths=[]
    for row in (here/'01-common.patch').read_text().splitlines():
        if row.startswith('+++ b/common/src/main/java/') and row.endswith('.java'):
            source_paths.append(a.source/row[6:])
    require(len(set(source_paths))==len(source_paths) and len(source_paths)>=23,'Incomplete common patch')
    fabric=a.source/'trailhome/fabric121'
    j=a.java_home/'bin'
    require(subprocess.check_output([j/'javac','-version'],text=True).startswith('javac 21.'),'JDK 21 required')
    def run(tool,*args):
        cap=['-J-Xmx430m','-J-XX:ActiveProcessorCount=2'] if tool=='javac' else ['-Xmx250m','-XX:ActiveProcessorCount=2']
        subprocess.run([j/tool,*cap,*args],check=True)
    outer=entries(a.upstream_jar.read_bytes())
    meta=json.loads(outer['fabric.mod.json'])
    listed=[p['file'] for p in meta['jars']]
    require(len(set(listed))==len(listed) and set(listed)=={n for n in outer if n.endswith('.jar')},'Undeclared upstream dependency')
    require(EXCLUDE|{COMMON,DESERT,OLD}<=set(listed),'Pinned JDBC dependency set missing')
    common=entries(outer[COMMON])
    with tempfile.TemporaryDirectory(prefix='trailhome-fabric-') as t:
        w=Path(t); cls=w/'common'; native=w/'native'; tools=w/'tools'
        for d in (cls,native,tools): d.mkdir()
        deps=[write_under(w,n,outer[n]) for n in sorted(listed)]
        compilecp=cp(*api,*deps)
        run('javac','--release','17','-encoding','UTF-8','-classpath',compilecp,
            '-processorpath',a.api_dir/'lombok.jar','-d',cls,*source_paths)
        helpers=sorted((fabric/'src/main/java').rglob('*.java'))
        require(len(helpers)==2,'Unexpected Fabric helper list')
        run('javac','--release','21','-encoding','UTF-8','-proc:none','-classpath',cp(cls,a.upstream_jar,a.game,compilecp),
            '-d',native,*helpers)
        run('javac','--release','17','-proc:none','-cp',a.asm,'-d',tools,*sorted((fabric/'tools').glob('*.java')))
        src=w/'inputs'; actors=w/'actors'
        for n in [HOST,ACTOR,PKG+'FabricHuskHomes$Adapter.class']:write_under(src,n,outer[n])
        tclass=cp(tools,a.asm)
        run('java','-cp',tclass,'PatchFabricAdapter',src,actors)
        run('java','-cp',tclass,'PatchWarmupActor',actors/ACTOR,native/ACTOR)
        run('java','-cp',tclass,'PatchSpawnDispatch',src/HOST,native/HOST)
        common.update(classfiles(cls))
        outer[COMMON]=pack(common)
        outer.update(classfiles(actors));outer.update(classfiles(native))
    original=entries((a.api_dir/'mariadb.jar').read_bytes())
    require('fabric.mod.json' not in original,'Expected unmodified Maven driver')
    fmeta=json.loads(entries(outer[OLD])['fabric.mod.json'])
    fmeta['version']='3.5.11'
    outer[NEW]=pack(original|{'fabric.mod.json':dump(fmeta)})
    for n in EXCLUDE|{OLD}:del outer[n]
    # Replace the embedded JSON-java namespace as a unit, removing old-only classes and stale POMs.
    shaded=entries(outer[DESERT]); json_java=entries(a.json_java.read_bytes())
    def json_part(n):return n.startswith(('org/json/','META-INF/maven/org.json/'))
    require(b'version=20230227' in shaded['META-INF/maven/org.json/json/pom.properties'],'Unexpected shaded JSON-java base')
    require(b'version=20260814' in json_java['META-INF/maven/org.json/json/pom.properties'],'Unexpected JSON-java replacement')
    outer[DESERT]=pack({n:d for n,d in shaded.items() if not json_part(n)}|{n:d for n,d in json_java.items() if json_part(n)})
    meta.update(name='Trailhome',version='4.11.2-trailhome-direct-qa2',
                description='MariaDB-backed homes and warps for a single Fabric server. Qualification build.')
    meta['jars']=[{'file':NEW if n==OLD else n} for n in listed if n not in EXCLUDE]
    outer['fabric.mod.json']=dump(meta)
    outer['META-INF/trailhome/NOTICE']=(here/'NOTICE').read_bytes()
    outer['META-INF/trailhome/LICENSE']=(here/'LICENSE').read_bytes()
    require({v['file'] for v in meta['jars']}=={n for n in outer if n.endswith('.jar')},'Unregistered runtime library')
    result=pack(outer)
    with a.output.open('xb') as out: out.write(result)
    print(hashlib.sha256(result).hexdigest(),a.output.name)

if __name__=='__main__':main()
