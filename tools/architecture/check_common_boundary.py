#!/usr/bin/env python3
"""Check an IGS common JAR and its embedding in actual native artifacts (offline)."""

import argparse
import hashlib
import os
import re
import subprocess
import sys
import zipfile
from pathlib import Path

FORBIDDEN = (
    "net.minecraft.", "net.minecraftforge.", "net.neoforged.", "net.fabricmc.",
    "com.mojang.brigadier.", "org.spongepowered.asm.", "org.bukkit.",
    "io.papermc.paper.", "com.velocitypowered.", "org.quiltmc.",
)
DEPENDENCY = re.compile(r"^\s+(\S+)\s+->\s+(\S+)\s+(.+?)\s*$")


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def read_jar(path):
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        if len(set(names)) != len(names):
            raise ValueError(f"{path.name}: duplicate archive entries")
        invalid = archive.testzip()
        if invalid is not None:
            raise ValueError(f"{path.name}: corrupt archive")
        return {
            name: archive.read(name)
            for name in names
            if name.endswith((".class", ".kotlin_module"))
        }


def class_major(data):
    if len(data) < 8 or data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("Invalid JVM class file")
    return int.from_bytes(data[6:8], "big")


def inspect_dependencies(jdeps, common, target, libraries):
    command = [str(jdeps), "--multi-release", str(target), "-verbose:class", "-filter:none"]
    if libraries:
        command.extend(("--class-path", os.pathsep.join(map(str,libraries))))
    command.append(str(common))
    result = subprocess.run(command, capture_output=True, text=True, timeout=120, check=False)
    if result.returncode != 0:
        raise ValueError("jdeps failed; use the matching JDK and complete verified common dependency classpath")
    refs = set()
    for line in result.stdout.splitlines():
        match = DEPENDENCY.match(line)
        if match is None:
            continue
        _, dependency, location = match.groups()
        refs.add(dependency)
        if dependency.startswith(FORBIDDEN):
            raise ValueError(f"Common module references native class {dependency}")
        if location == "not found":
            raise ValueError(f"Unresolved common dependency {dependency}")
    return refs


def check(jdeps, common, target, libraries, artifacts):
    entries = read_jar(common)
    classes = {name: data for name,data in entries.items() if name.endswith(".class")}
    if not classes:
        raise ValueError("Common archive contains no JVM classes")
    if any(name.startswith("META-INF/versions/") for name in classes):
        raise ValueError("Common multi-release bytecode needs a separate explicit qualification")
    for name,data in classes.items():
        class_name = name[:-6].replace("/",".")
        if class_name.startswith(FORBIDDEN):
            raise ValueError(f"Common archive includes native class {class_name}")
        if class_major(data) > target + 44:
            raise ValueError(f"{name}: class file target exceeds Java {target}")
    refs = inspect_dependencies(jdeps, common, target, libraries)
    for artifact in artifacts:
        native = read_jar(artifact)
        for name,data in entries.items():
            if native.get(name) != data:
                raise ValueError(f"{artifact.name}: common entry missing or changed: {name}")
    print(f"PASS: {len(classes)} common classes; {len(refs)} reported dependency references; {len(artifacts)} native artifacts.")
    print(f"Common SHA-256: {sha256(common.read_bytes())}")
    for artifact in artifacts:
        print(f"{artifact.name}: {sha256(artifact.read_bytes())}")
    print("Static bytecode/embedding check only. This is not loader startup, reflection, source or gameplay acceptance.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jdeps", required=True,type=Path, help="Matching JDK bin/jdeps path")
    parser.add_argument("--java",required=True,type=int,choices=(17,21))
    parser.add_argument("--common",required=True,type=Path)
    parser.add_argument("--dependency",action="append",type=Path,default=[],help="Verified common-only dependency JAR (repeatable)")
    parser.add_argument("--artifact",action="append",type=Path,default=[],help="Native JAR expected to embed the common classes (repeatable)")
    args = parser.parse_args()
    try:
        check(args.jdeps,args.common,args.java,args.dependency,args.artifact)
        return 0
    except (OSError,ValueError,zipfile.BadZipFile,subprocess.TimeoutExpired) as exc:
        print("HOLD:",str(exc),file=sys.stderr)
        return 1

if __name__ == "__main__":
    sys.exit(main())
