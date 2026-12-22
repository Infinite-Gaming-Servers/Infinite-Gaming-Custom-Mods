"""Verify the complete Fabric 1.21.1 source tree without a predecessor mod JAR.
Requires a locally provisioned, pinned development SDK; does not fetch or publish files.
This verification program is not the normal Loom build or a distribution pipeline.
"""
from argparse import ArgumentParser
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
from tempfile import TemporaryDirectory
from hashlib import sha256
import json, os, subprocess
def digest(path):
    return sha256(path.read_bytes()).hexdigest()
def add(out, name, data):
    i=ZipInfo(name,(2026,1,1,0,0,0));i.compress_type=ZIP_DEFLATED;out.writestr(i,data)
def main():
    ap=ArgumentParser(description=__doc__)
    for name in ['jdk','game','mappings','remapper','luckperms','command','lifecycle','api-base','extras','driver','minecraft-libs','fabric-libs','output']:
        ap.add_argument('--'+name,required=True,type=Path)
    args=ap.parse_args()
    root=Path(__file__).resolve().parents[1];sdk=Path(__file__).with_name('fabric-sdk-lock.json')
    lock=json.loads(sdk.read_text())
    ordered=['game','mappings','remapper','luckperms','command','lifecycle','api_base','extras','driver']
    for k in ordered:
        if digest(getattr(args,k))!=lock['inputs'][k]:raise ValueError('Unexpected SDK input: '+k)
    def libraries(directory,key):
        files=sorted(directory.glob('*.jar'))
        if {p.name:digest(p) for p in files}!=lock['libraries'][key]:raise ValueError('Unexpected library set: '+key)
        return files
    mc=libraries(args.minecraft_libs,'minecraft');fl=libraries(args.fabric_libs,'fabric')
    output=args.output.resolve()
    if output.exists():raise FileExistsError(output)
    module=root/'Fabric/Infinite-Prism/1.21.1';shared=root/'shared/Infinite-Prism'
    roots=[module]+[shared/d for d in ['common','modern','mc121','snowfade']]
    files=sorted(f for d in roots for f in (d/'src/main/java').rglob('*.java'))
    cp=[args.luckperms,args.command,args.lifecycle,args.api_base,args.game]+mc+fl+[args.extras]
    jdk=args.jdk/'bin';java=jdk/'java';javac=jdk/'javac'
    run=lambda cmd:subprocess.run(list(map(str,cmd)),check=True)
    with TemporaryDirectory(prefix='prism-fabric-build-') as path:
        tmp=Path(path);classes=tmp/'classes';classes.mkdir()
        run([javac,'-J-XX:ActiveProcessorCount=2','--release','21','-proc:none','-encoding','UTF-8','-cp',os.pathsep.join(map(str,cp)),'-d',classes]+files)
        named=tmp/'named.jar';inter=tmp/'inter.jar'
        with ZipFile(named,'w') as z:
            for f in sorted(classes.rglob('*.class')): add(z,f.relative_to(classes).as_posix(),f.read_bytes())
        run([java,'-XX:ActiveProcessorCount=2','-Xmx470m','-cp',args.remapper,'net.fabricmc.tinyremapper.Main',named,inter,args.mappings,'named','intermediary','--mixin',args.luckperms,args.command,args.lifecycle,args.game]+mc+fl+[args.extras,args.api_base])
        with ZipFile(output,'x') as out,ZipFile(inter) as z:
            for n in sorted(z.namelist()):
                if n.endswith('.class'):add(out,n,z.read(n))
            for d in [module/'src/main/resources',shared/'common/src/main/resources']:
                for f in sorted(x for x in d.rglob('*') if x.is_file()):
                    name=f.relative_to(d).as_posix();data=f.read_bytes()
                    if name=='fabric.mod.json':data=data.replace(b'${modVersion}',b'1.0.0')
                    add(out,name,data)
            add(out,'META-INF/prism-catalog/mariadb-java-client-3.5.11.jar',args.driver.read_bytes())
    print('Fresh Fabric validation artifact:',digest(output))
if __name__=='__main__':main()
