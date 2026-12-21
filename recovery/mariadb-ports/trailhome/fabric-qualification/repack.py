"""Repack official Fabric inputs only for local qualification, never a release."""
import hashlib
import io
import json
from pathlib import Path
import zipfile

p = Path('build-input/huskhomes-fabric.jar')
expected = 'eddbb6d69723649f87dc260e90aa0b3972c5ada02fb674832cd9beab492bd223898398da6c334f29661d4cd6cf1d27a94cb3c017f088fe87b6dfe73351987a9a'
if hashlib.sha512(p.read_bytes()).hexdigest() != expected:
    raise SystemExit('Mismatched upstream Fabric release')
if hashlib.sha256(Path('build-input/jars/mariadb.jar').read_bytes()).hexdigest() != '42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4':
    raise SystemExit('Mismatched Connector/J')
common = 'META-INF/jars/HuskHomes-Common-4.11.2.jar'
driver_old = 'META-INF/jars/mariadb-java-client-3.5.3.jar'
driver_new = 'META-INF/jars/mariadb-java-client-3.5.11.jar'

def repack(source, updates):
    b = io.BytesIO()
    with zipfile.ZipFile(source) as z, zipfile.ZipFile(b, 'w', compression=zipfile.ZIP_DEFLATED) as out:
        for n in sorted(set(z.namelist()).union(updates)):
            v = updates[n] if n in updates else z.read(n)
            if v is not None:
                out.writestr(zipfile.ZipInfo(n), v, compress_type=zipfile.ZIP_DEFLATED, compresslevel=6)
    return b.getvalue()

with zipfile.ZipFile(p) as z:
    with zipfile.ZipFile(io.BytesIO(z.read(driver_old))) as old:
        driver_meta = json.loads(old.read('fabric.mod.json'))
    driver_meta['version'] = '3.5.11'
    meta = json.loads(z.read('fabric.mod.json'))
    meta['name'] = 'Trailhome (recovery qualification)'
    meta['version'] = '4.11.2-trailhome-mariadb-qa1'
    for entry in meta['jars']:
        if entry['file'] == driver_old:
            entry['file'] = driver_new
    classes = {str(f.relative_to('patched-classes')): f.read_bytes() for f in Path('patched-classes').rglob('*.class')}
    if not classes or any(not n.startswith('net/william278/huskhomes/') for n in classes):
        raise SystemExit('Compiled patch class allowlist failed')
    updates = {
        common: repack(io.BytesIO(z.read(common)), classes),
        driver_old: None,
        driver_new: repack('build-input/jars/mariadb.jar', {'fabric.mod.json': json.dumps(driver_meta).encode()}),
        'fabric.mod.json': json.dumps(meta).encode(),
    }
    target = Path('lab/mods/trailhome-fabric-recovery-qualification.jar')
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(repack(p, updates))
    print(hashlib.sha256(target.read_bytes()).hexdigest(), target)
