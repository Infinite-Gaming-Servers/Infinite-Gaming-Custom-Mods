"""Confirm the two upstream menu routes and stock custom item preview decision; no server startup."""
import hashlib,os,re,subprocess
from pathlib import Path
j=Path(os.environ['JDK21'])/'bin/javap'
jar=Path(os.environ['EXCELLENTCRATES_661'])
assert hashlib.sha256(jar.read_bytes()).hexdigest()=='7ce3377f9f214c629fb4bf15fb2d5a617a4c4fa6d4988c209324a9867e2965fb'
def inspect(cls,verbose=False):
 return subprocess.check_output([j,'-classpath',jar,'-p','-v' if verbose else '-c','su.nightexpress.excellentcrates.crate.'+cls],text=True)
item=inspect("reward.impl.ItemReward")
body=item.split(' AdaptedItem getPreview();')[-1] if ' AdaptedItem getPreview();' in item else item.split(' public su.nightexpress.nightcore.bridge.item.AdaptedItem getPreview();')[1].split('  public ')[0]
assert re.search(r'getfield\s+[^\n]+customPreview:Z\s+4: ifne\s+19',body)
assert 'AbstractReward.getPreview:' in body and 'InterfaceMethod java/util/List.getFirst:' in body
load=item.split('protected void loadAdditional(')[1].split('protected void writeAdditional')[0]
assert 'iconst_0' in load and 'ConfigValue.create:' in load and 'setCustomPreview:' in load
assert '.Custom_Preview' in inspect('reward.impl.ItemReward',True)
assert '.PreviewData' in inspect('reward.AbstractReward',True)
for name in ('PreviewMenu','MilestonesMenu'):
 s=inspect('menu.'+name)
 assert 'Reward.getPreviewItem:' in s and 'NightItem.fromItemStack:' in s
 print('PASS upstream',name,'selects adapted reward preview')
print('PASS upstream decimal branches choose custom preview or first content; switch default false and field paths present')
