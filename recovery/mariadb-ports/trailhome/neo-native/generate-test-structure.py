"""Create a synthetic all-air GameTest template, with no distributed game assets."""
from pathlib import Path
import gzip
p=Path('src/proof/resources/data/trailhome/structure/empty.nbt')
p.parent.mkdir(parents=True,exist_ok=True)
p.write_bytes(gzip.compress(bytes.fromhex(
    '0a000003000b4461746156657273696f6e00000f7309000473697a650300000003'
    '00000003000000030000000309000770616c657474650a000000010800044e616d'
    '65000d6d696e6563726166743a61697200090006626c6f636b730a000000000900'
    '08656e7469746965730a0000000000'
),mtime=0))
