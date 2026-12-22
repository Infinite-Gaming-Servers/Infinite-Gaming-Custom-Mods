#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Offline check of exact artifact, notice and component identities. Never starts a game or service."""
import argparse, hashlib, io, json, sys, tarfile, zipfile
from pathlib import Path
HOME = Path(__file__).resolve().parents[1]
GROUPS = {"gson":"Gson", "maria":"MariaDB-Connector-J", "netty":"Netty", "nuvotifier":"NuVotifier"}
def check(b, message):
    if not b: raise ValueError(message)
def digest(d): return hashlib.sha256(d).hexdigest()
def manifest(p):
    return {n:h for h,n in (s.split("  ") for s in p.read_text().splitlines())}
def report(art, vendor):
    art=Path(art); vendor=Path(vendor)
    pins=manifest(HOME/"gateway/ARTIFACTS.sha256")
    check(set(pins)=={p.relative_to(art).as_posix() for p in art.rglob("*") if p.is_file()}, "artifact set mismatch")
    results=[]; notices=0; declared=0; relocated=0
    for n,h in sorted(pins.items()):
        d=(art/n).read_bytes();check(digest(d)==h, f"artifact mismatch: {n}")
        with zipfile.ZipFile(io.BytesIO(d)) as z:
            gav=[]
            for p in sorted(z.namelist()):
                if p.startswith("META-INF/maven/") and p.endswith("/pom.properties"):
                    kv=dict(l.split("=",1) for l in z.read(p).decode().splitlines() if l and not l.startswith(("#","!")))
                    g,a,v=(kv[k] for k in ("groupId","artifactId","version"))
                    check(p==f"META-INF/maven/{g}/{a}/pom.properties","Maven coordinates mismatch")
                    gav.append(f"{g}:{a}:{v}")
            if n.startswith("runtime/netty-common-"):
                relocated=sum(x.startswith("io/netty/util/internal/shaded/org/jctools/") and x.endswith(".class") for x in z.namelist())
                check("org.jctools:jctools-core:4.0.5" in gav and relocated==117,"unexpected relocated component")
            declared+=len(gav)
            results.append({"artifact":n,"sha256":h,"declared_maven_components":gav})
    check(len(pins)==16 and declared==11,"component list mismatch")
    for line in (HOME/"licenses/UPSTREAM-SOURCES.txt").read_text().splitlines():
        h,n,url=line.split("  ");d=(vendor/n).read_bytes()
        check(digest(d)==h,f"source revision mismatch: {n}")
        grp=GROUPS[n.split(".")[0]]
        with tarfile.open(fileobj=io.BytesIO(d),mode="r:gz") as t:
            prefix=t.getmembers()[0].name.split("/")[0]
            for p in sorted((HOME/"licenses"/grp).rglob("*")):
                if p.is_file():
                    member=t.extractfile(prefix+"/"+p.relative_to(HOME/"licenses"/grp).as_posix())
                    check(member and member.read()==p.read_bytes(),"notice bytes differ: "+p.name); notices+=1
    check(notices==36,"notice set mismatch")
    for n,h in manifest(HOME/"UPSTREAM-JAVA.sha256").items():check(digest((HOME/n).read_bytes())==h,"upstream Java changed")
    return {"artifacts":results,"upstream_notice_files":notices,"relocated_jctools_classes":relocated,"release":"HOLD"}
if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("artifact_root",help="prepared directory with exactly the 16 files/paths in gateway/ARTIFACTS.sha256")
    p.add_argument("source_archives",help="directory with the four exact upstream source archives in licenses/UPSTREAM-SOURCES.txt")
    a=p.parse_args()
    try: print(json.dumps(report(a.artifact_root,a.source_archives),sort_keys=True,indent=2))
    except (ValueError,KeyError,OSError,tarfile.TarError,zipfile.BadZipFile) as e:sys.exit("Source inventory rejected: "+str(e))
