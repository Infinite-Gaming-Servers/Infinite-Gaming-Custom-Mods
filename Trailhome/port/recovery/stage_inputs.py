#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Stage the hash-locked release dependencies from explicitly supplied vendor JAR files."""
import argparse
import hashlib
import io
import json
import os
import tempfile
import zipfile
from pathlib import Path

ap=argparse.ArgumentParser(description=__doc__)
ap.add_argument('--output',required=True,type=Path)
ap.add_argument('jars',nargs='+',type=Path,help='Vendor JAR files; no recursive filesystem search')
a=ap.parse_args()
here=Path(__file__).resolve().parent
targets={}
for row in (here/'fabric-compile-inputs.sha256').read_text().splitlines():
    h,n=row.split('  ');targets.setdefault(h,[]).append('api/'+n)
for n,h in json.loads((here/'native-inputs.json').read_text())['libraries'].items():
    targets.setdefault(h,[]).append('libraries/'+n)
targets['7dd2de1533e766e2b6c07d8194da85145ad313a167a4760050f5c9b6839604fe']=['json-java.jar']
if a.output.exists(): ap.error('Output directory must not exist')
for path in a.jars:
    if not path.is_file() or path.stat().st_size>200_000_000: ap.error('Expected a vendor JAR, at most 200 MB')
seen=set(); total=0
def scan(blob,depth,stage):
    global total
    h=hashlib.sha256(blob).hexdigest()
    if h in seen:return
    seen.add(h)
    if h in targets:
        for n in targets[h]:
            dest=stage/n;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(blob)
    if depth==3:return
    with zipfile.ZipFile(io.BytesIO(blob)) as z:
        for i in z.infolist():
            if not i.filename.startswith('META-INF/jars/') or not i.filename.endswith('.jar'):continue
            total+=i.file_size
            if i.file_size>100_000_000 or total>1_000_000_000:raise ValueError('Nested vendor JAR limit exceeded')
            scan(z.read(i),depth+1,stage)
with tempfile.TemporaryDirectory(dir=a.output.parent) as t:
    stage=Path(t)/'inputs';stage.mkdir()
    for p in a.jars: scan(p.read_bytes(),0,stage)
    missing=[n for h,ns in targets.items() if h not in seen for n in ns]
    if missing:ap.error('Missing pinned input(s): '+', '.join(sorted(missing)))
    if a.output.exists():ap.error('Output exists')
    os.rename(stage,a.output)
print('Staged',sum(map(len,targets.values())),'locked input paths')
