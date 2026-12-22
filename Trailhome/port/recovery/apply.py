"""Apply the pinned, source-only Trailhome native overlay to a clean upstream checkout."""
import hashlib
from pathlib import Path
import subprocess
import sys

REVISION = "e214eb17c6c45ea1388e62ce09eab447f876e328"
here = Path(__file__).resolve().parent
git = lambda *args: subprocess.check_output(["git", *args], text=True).strip()
if git("rev-parse", "HEAD") != REVISION:
    sys.exit("Use the pinned HuskHomes 4.11.2 revision.")
if Path(git("rev-parse", "--show-toplevel")).resolve() != Path.cwd().resolve():
    sys.exit("Run from the root of the upstream checkout.")
if git("status", "--porcelain", "--untracked-files=all"):
    sys.exit("Use a clean checkout without local modifications or untracked files.")
patches = []
for line in (here / "SHA256SUMS").read_text().splitlines():
    checksum, name = line.split("  ")
    if Path(name).name != name or not name.endswith(".patch"):
        sys.exit("Invalid patch name in manifest.")
    path = here / name
    if hashlib.sha256(path.read_bytes()).hexdigest() != checksum:
        sys.exit("Incorrect patch contents: " + name)
    patches.append(str(path))
if len(set(patches)) != 5 or len(patches) != 5:
    sys.exit("Expected five distinct source patches.")
subprocess.run(["git", "apply", "--check", *patches], check=True)
subprocess.run(["git", "apply", *patches], check=True)
print("Applied Trailhome common, Forge, NeoForge and Fabric source.")
