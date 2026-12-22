"""Check upstream's actual cost-reader, eligibility and menu behavior in the pinned release."""
import hashlib, os, re, subprocess
from pathlib import Path

j = Path(os.environ['JDK21']) / 'bin/javap'
source = Path(os.environ['EXCELLENTCRATES_661'])
if hashlib.sha256(source.read_bytes()).hexdigest() != '7ce3377f9f214c629fb4bf15fb2d5a617a4c4fa6d4988c209324a9867e2965fb':
    raise SystemExit('Incorrect ExcellentCrates release')

def dump(cls, *flags):
    return subprocess.check_output([j, '-p', *flags, '-cp', source, 'su.nightexpress.excellentcrates.' + cls], text=True)

def method(src, name, *calls):
    text = src.split(name, 1)[1].split('\n\n', 1)[0]
    offsets = [text.index(c) for c in calls]
    if offsets != sorted(offsets):
        raise RuntimeError(name + ' does not match expected call order')

cost = dump('crate.cost.Cost', '-c')
method(cost, 'boolean isAvailable()', 'isEnabled:', 'isValid:')
method(cost, 'boolean canAfford(', 'Field entries:', 'Stream.allMatch:')
method(cost, 'static su.nightexpress.excellentcrates.crate.cost.Cost read(', 'ItemHelper.readOrPlaceholder:', 'FileConfig.getSection:', 'Set.forEach:')
key = dump('crate.cost.entry.impl.KeyCostEntry','-c')
method(key, 'boolean hasEnough(', 'countKeys:', 'Field amount:', 'if_icmplt')
crate = dump('crate.impl.Crate','-c')
method(crate, 'getAnyCost(org.bukkit.entity.Player)', 'getCosts:', 'Stream.filter:', 'Stream.findAny:')
view = dump('crate.menu.OpeningCostMenu', '-c')
method(view, 'void onPrepare(', 'Crate.getCosts:', 'Stream.filter:', 'Stream.toList:', 'Cost.getIconStack:')
if not re.search(r'REF_invokeVirtual [^\n]+Cost\.isAvailable:',dump('crate.menu.OpeningCostMenu', '-v')):
    raise RuntimeError('Upstream menu filter no longer matches')
print('PASS pinned 6.6.1 upstream: alternatives, named cost icons, required entries, key quantities, availability and menu inclusion.')
