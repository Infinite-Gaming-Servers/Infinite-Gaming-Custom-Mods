#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Offline parity check: pinned experience.yml and a user-supplied, unmodified Java 1.21.1 client JAR."""
from pathlib import Path
from zipfile import ZipFile
import hashlib, json, re, sys

def need(value, message):
    if not value: raise SystemExit(message)
if len(sys.argv)!=3: raise SystemExit(__doc__)
raw=Path(sys.argv[1]).read_bytes()
need(hashlib.sha256(raw).hexdigest()=='15049dadefe3a4d2deaa6b811585f6353dcc32d3f4141ff550762463bf0bc170','Wrong upstream mcMMO input')
text=raw.decode().rsplit('    Excavation:\n',1)[1].split('    Woodcutting:\n',1)[0]
up={a.lower():int(b) for a,b in re.findall(r'^        (\w+): (\d+)\s*$',text,re.M)}
file=Path(__file__).resolve().parents[3]/'Common/1.21.1/src/main/java/igs/skillwork/GatheringCatalog.java'
decl=file.read_text().split('enum Dig {',1)[1].split(';',1)[0]
rows={name.lower():(int(xp),item,alt or None,int(count or 1)) for name,xp,item,alt,count in re.findall(r'([A-Z_]+)\((\d+),"([a-z_]+)"(?:,"([a-z_]+)"|,(\d+))?\)', decl)}
absent={'snow_bricks','snow_brick_stairs','snow_brick_slab','snow_brick_wall'}
need(set(up)-set(rows)==absent and set(rows)<=set(up),'Unexpected upstream block set')
with ZipFile(sys.argv[2]) as z:
    need(json.loads(z.read('version.json'))['id']=='1.21.1','Wrong Minecraft version')
    names=set(z.namelist()); shovels=set(json.loads(z.read('data/minecraft/tags/block/mineable/shovel.json'))['values'])
    for key in absent:
        need('assets/minecraft/blockstates/'+key+'.json' not in names,'Unexpected registered blockstate '+key)
        print('PASS DIG-DATA no vanilla blockstate: '+key)
    for key,(xp,item,alt,count) in rows.items():
        need(up[key]==xp and 'minecraft:'+key in shovels,'Mismatch in stock XP or shovel tag: '+key)
        j=json.loads(z.read('data/minecraft/loot_table/blocks/'+key+'.json'))['pools']
        need(len(j)==1 and j[0]['rolls']==1 and len(j[0]['entries'])==1,'Unknown loot pool: '+key)
        e=j[0]['entries'][0]
        if key=='snow':
            children=e['children'][0]['children']
            need(len(children)==8 and all(c['name']=='minecraft:snowball' and int(c['conditions'][0]['properties']['layers'])==i and c['functions'][0]['count']==i for i,c in enumerate(children,1)),'Wrong snow-layer yield')
        else:
            if e['type']=='minecraft:alternatives':
                silk,e=e['children']
                need('minecraft:silk_touch' in json.dumps(silk['conditions']),'Unexpected silk branch: '+key)
            if key=='gravel':
                rare,e=e['children'];chance=rare['conditions'][0]
                need(rare['name']=='minecraft:'+alt and chance['condition']=='minecraft:table_bonus' and chance['enchantment']=='minecraft:fortune' and chance['chances'][0]==0.1,'Unknown gravel alternate')
            need(e['type']=='minecraft:item' and e['name']=='minecraft:'+item,'Wrong native item: '+key)
            counts=[f['count'] for f in e.get('functions',[]) if f['function']=='minecraft:set_count' and not f['add']]
            need((counts or [1])==[count],'Wrong native quantity: '+key)
        print('PASS DIG-DATA '+key+': pinned '+str(xp)+' XP, stock shovel tag and unenchanted loot')
