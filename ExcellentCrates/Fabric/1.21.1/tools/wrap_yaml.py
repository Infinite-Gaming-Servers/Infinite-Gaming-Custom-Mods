"""Reproduce the pinned Fabric metadata wrapper from the released Maven archive.

No arbitrary archive is modified: exact source and result hashes are required.
Existing local entries and central records are copied without recompression.
"""
import binascii, hashlib, io, json, struct, sys, zlib, zipfile
from pathlib import Path
ORIGINAL = 'c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37'
WRAPPED = '07cdaaa52401f4b4986f25d342e63690385193e367ba129a48351a5b953a8ef8'
def wrap(src):
    text = hashlib.sha256(src).hexdigest()
    if text == WRAPPED: return src
    if text != ORIGINAL: raise ValueError('Expected released SnakeYAML Engine 2.10 Maven JAR')
    name = b'fabric.mod.json'
    entry = json.dumps({'schemaVersion':1, 'id':'org_snakeyaml_snakeyaml-engine', 'version':'2.10',
        'name':'snakeyaml-engine','custom':{'fabric-loom:generated':True}}, indent=2).encode('utf-8')
    crc = binascii.crc32(entry)
    encoder=zlib.compressobj(6,zlib.DEFLATED,-15)
    encoded=encoder.compress(entry)+encoder.flush()
    eocd=struct.Struct('<4s4H2IH')
    sig, disk, directory_disk, n, m, dirsize, pos, comment = eocd.unpack(src[-22:])
    if (sig,disk,directory_disk,n,comment)!=(b'PK\x05\x06',0,0,m,0) or pos+dirsize!=len(src)-22:
        raise ValueError('Unexpected source archive directory')
    # Stored DOS timestamp 1980-01-01; use a descriptor just like the pinned Fabric wrapper.
    header=struct.pack('<4s5H3I2H',b'PK\x03\x04',20,0x808,8,0,33,0,0,0,len(name),0)+name
    local=header+encoded+struct.pack('<4s3I',b'PK\x07\x08',crc,len(encoded),len(entry))
    central=struct.pack('<4s6H3I5H2I',b'PK\x01\x02',20,20,0x808,8,0,33,crc,len(encoded),len(entry),len(name),0,0,0,0,0,pos)+name
    out=src[:pos]+local+src[pos:pos+dirsize]+central+eocd.pack(sig,0,0,n+1,n+1,dirsize+len(central),pos+len(local),0)
    if hashlib.sha256(out).hexdigest()!=WRAPPED: raise ValueError('Wrapper output differs from pinned digest')
    with zipfile.ZipFile(io.BytesIO(src)) as old,zipfile.ZipFile(io.BytesIO(out)) as new:
        if new.namelist()!=old.namelist()+['fabric.mod.json'] or any(old.read(n)!=new.read(n) for n in old.namelist()):
            raise ValueError('Original contents not preserved')
    return out
if __name__=='__main__':
    Path(sys.argv[2]).write_bytes(wrap(Path(sys.argv[1]).read_bytes()))
