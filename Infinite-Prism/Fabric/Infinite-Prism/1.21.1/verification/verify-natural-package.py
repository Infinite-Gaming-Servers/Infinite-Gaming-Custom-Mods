"""Check a remapped Fabric 1.21.1 Infinite Prism JAR; this does not run the game."""
import hashlib
import io
import json
import sys
from zipfile import ZipFile

ROOT = 'com/infinitegamingservers/prism/'
JDBC = 'META-INF/prism-catalog/mariadb-java-client-3.5.11.jar'
PIN = '42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4'
MIXINS = {
    'infinite_prism.snowform.mixins.json': {
        'SnowFormSelectionMixin', 'SnowFormResultMixin'},
    'infinite_prism.natural.mixins.json': {
        'SnowFadeSelectionMixin', 'SnowFadeResultMixin',
        'IceFormSelectionMixin', 'IceFormResultMixin',
        'CropSchedulerMixin', 'CropCommitMixin'},
}
def check(condition, name):
    if not condition:
        raise ValueError(name)
    print('PASS', name)

def main(jar):
    with ZipFile(jar) as z:
        names = set(z.namelist())
        check(len(names) == len(z.namelist()) and z.testzip() is None, 'ZIP integrity and unique archive paths')
        metadata = json.loads(z.read('fabric.mod.json'))
        check(metadata['id'] == 'infinite_prism' and metadata['environment'] == 'server', 'dedicated-server mod identity')
        entrypoints = metadata['entrypoints']['server']
        check(len(set(entrypoints)) == len(entrypoints), 'no duplicate server initializers')
        for cls in ('FabricPrism', 'NaturalAuditEntrypoint', 'SnowFormEntrypoint'):
            cls_path = ROOT + cls
            check(cls_path.replace('/', '.') in entrypoints and cls_path + '.class' in names, 'registered initializer: ' + cls)
        for path, mixins in MIXINS.items():
            config = json.loads(z.read(path))
            check(path in metadata['mixins'] and set(config['server']) == mixins, 'registered mixin list: ' + path)
            check(config['required'] and config['injectors']['defaultRequire'] == 1, 'required native injection: ' + path)
            check(all(ROOT + 'mixin/' + mixin + '.class' in names for mixin in mixins), 'mapped mixin classes present: ' + path)
        for cls, writer in [('SnowFadeAudit','MariaSnowWriter'),('IceFormAudit','MariaIceWriter'),
                            ('CropGrowthAudit','MariaGrowthWriter'),('SnowFormAudit','MariaSnowFormWriter')]:
            check({ROOT + cls + '.class', ROOT + writer + '.class'} <= names, 'distinct observer + sink: ' + cls)
        check(all(ROOT + c + '.class' in names for c in ['ClearLag','CleanupConfig','PokemonCleanup']), 'existing cleanup and its protections present')
        check(not any(n.startswith('org/mariadb/jdbc/') for n in names), 'no flattened JDBC classes')
        data = z.read(JDBC)
        check(hashlib.sha256(data).hexdigest() == PIN, 'pinned nested Connector/J')
        with ZipFile(io.BytesIO(data)) as db:
            check('org/mariadb/jdbc/Driver.class' in db.namelist(), 'JDBC entry point present in sealed archive')

if __name__ == '__main__':
    if len(sys.argv) != 2: raise SystemExit('usage: python3 verify-natural-package.py <remapped-fabric-mod.jar>')
    main(sys.argv[1])
