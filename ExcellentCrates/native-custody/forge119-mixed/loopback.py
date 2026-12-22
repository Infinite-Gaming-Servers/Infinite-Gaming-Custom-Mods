import fcntl,socket,struct
from pathlib import Path
with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as s:
    args=struct.pack("16sh14x",b"lo",0)
    result=fcntl.ioctl(s,0x8913,args)
    flags=struct.unpack("16sh14x",result)[1]
    fcntl.ioctl(s,0x8914,struct.pack("16sh14x",b"lo",flags|1))
if [line.split(":",1)[0].strip() for line in Path("/proc/self/net/dev").read_text().splitlines()[2:]]!=["lo"]:
    raise SystemExit("loopback-only network namespace required")
