#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Print expected database rows from immutable native fixture coordinates."""
import hashlib,pathlib,sys,uuid
source=pathlib.Path(sys.argv[1]).read_text().splitlines()
if len(source)!=17 or not source[-1].startswith('reserve:sand\t'): raise ValueError('Invalid fixture row count')
expected={'clay':40,'dirt':40,'rooted_dirt':60,'coarse_dirt':40,'podzol':40,'grass_block':40,'gravel':40,'mycelium':40,'sand':40,'red_sand':40,'snow':20,'snow_block':40,'soul_sand':40,'soul_soil':40,'mud':80,'muddy_mangrove_roots':90}
out=[]
for line in source[:-1]:
    key,pos=line.split('\t'); assert key.startswith('minecraft:');row=key[10:];v=expected.pop(row);dim='the_nether' if row in ('soul_sand','soul_soil') else 'overworld'
    b=hashlib.md5(f'skillwork:block:v1:minecraft:{dim}:{int(pos)}'.encode(),usedforsecurity=False).digest()
    out.append(f'{uuid.UUID(bytes=b,version=3).hex.upper()}\t{331:032X}\t3\t{v}')
assert not expected
print('\n'.join(sorted(out)))
