from pathlib import Path
import re
root=Path("../fabric/src/main/java/net/william278/huskhomes/event")
out=Path("src/main/java/net/william278/huskhomes/neoforge")
names=re.findall(r'\b([A-Z]\w+Callback)\.SUPPLIER\.apply\(', (root/'FabricEventDispatcher.java').read_text())
names.append('RandomTeleportCallback')
imports=set()
parts=[]
for name in sorted(set(names)):
 src=(root/(name+'.java')).read_text()
 imports.update(v for v in re.findall(r'^import (.*?);$',src,re.M) if not v.startswith('net.fabricmc.'))
 supp=re.search(r'^    (.+?SUPPLIER\s*=.*?)(?=\n\})',src,re.M|re.S).group(1)
 supp=supp[supp.index('SUPPLIER'):] if False else src.split('SUPPLIER',1)[0].rsplit('\n',1)[-1]+src[src.index('SUPPLIER'):]
 supp=supp[:supp.rindex('};')+2]
 supp=re.sub(r'\n\s*(?:@NotNull\s+)?public (?:@NotNull )?Event<[^>]+> getEvent\(\) \{\s*return EVENT;\s*\}', '', supp)
 if 'Event<' in supp: raise Exception(name)
 supp=supp.replace('SUPPLIER',name.removesuffix('Callback'))
 parts.append('    static '+supp.strip())
header='// Apache-2.0; adapted from HuskHomes Fabric event callbacks by William278 and contributors.\npackage net.william278.huskhomes.neoforge;\n\nimport net.william278.huskhomes.event.*;\n'
header+='\n'.join('import '+v+';' for v in sorted(imports))
(out/'CommonEvents.java').write_text(header+'\n\nfinal class CommonEvents {\n'+ '\n\n'.join(parts)+'\n}\n')
d=(root/'FabricEventDispatcher.java').read_text()
start=d.index('    @Override\n    @NotNull\n    default ITeleportEvent')
end=d.index('    @Override\n    @NotNull\n    FabricHuskHomes getPlugin();')
methods=re.sub(r'([A-Z]\w+)Callback\.SUPPLIER','CommonEvents.\\1',d[start:end])
lines=[v for v in d.splitlines() if v.startswith('import ') and not any(x in v for x in ('FabricHuskHomes','InteractionResult','reflect','logging'))]
(out/'NeoEvents.java').write_text(header.split('import net.william278.huskhomes.event.*;')[0]+'import net.william278.huskhomes.event.*;\n'+ '\n'.join(lines)+'\n\npublic interface NeoEvents extends EventDispatcher {\n'
'''    final class CommonHook extends net.neoforged.bus.api.Event implements net.neoforged.bus.api.ICancellableEvent {
        private final Event event;
        CommonHook(Event event) { this.event = event; }
        public Event event() { return event; }
    }
    @Override default <T extends Event> boolean fireIsCancelled(T event) {
        CommonHook hook = new CommonHook(event);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(hook);
        return hook.isCanceled() || event instanceof CancellableEvent cancellable && cancellable.isCancelled();
    }
'''+methods+'''    @Override default IRandomTeleportEvent getRandomTeleportEvent(Teleport teleport) {
        return CommonEvents.RandomTeleport.apply(teleport);
    }
}
''')
