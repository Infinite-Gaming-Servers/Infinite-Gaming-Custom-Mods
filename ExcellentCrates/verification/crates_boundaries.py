"""Offline package/namespace and pre-EULA evidence checks (GPL-3.0-only)."""
import argparse
import hashlib
import re
import subprocess
from pathlib import Path
from zipfile import ZipFile

# Exact class families, including explicitly reviewed nested/anonymous classes.
# These qualification companions are not server releases.
COMMON = ("FreeQuote InertWitnessMod MixedQuote:Mode MixedReceiptObserver:Seen,Terminal,Witness "
          "MixedTiming:Daily,Fixed,Pin,Window ReceiptObserver:Evidence,LocalEndpoint,Seen,State")
LEGACY = COMMON + " LegacyMixedWitness LegacySavedWitness:Image,Pair"
PROFILES = {
    "offer-planner": ("dev/igs/recovery", 61, "COPYING",
                      "Maria:1 MixedCustodyProof:DailyStatus,Eligibility,Mode,Observation,Paired,Quote,Receipt,Result,State "
                      "NativeOfferPlanner:Held,Request,Status,Terms WeightedPolicy:Catalog,Daily,Draw,Fixed,Pin,Reward,Tier,Window", None),
    "forge119-mixed": ("dev/igs/crates/forgewitness", 61, "META-INF/mods.toml", LEGACY, "LegacySavedWitness"),
    "forge119-paid-issued": ("dev/igs/crates/forgewitness", 61, "META-INF/mods.toml", "FreeQuote InertWitnessMod "
                             "LegacyPaidWitness:Bound,Mode,Pair LegacySavedWitness:Image,Pair,Raw", "LegacySavedWitness"),
    "forge120-free-physical-diagnostics": ("dev/igs/crates/forgewitness", 61, "META-INF/mods.toml", LEGACY +
                                          " PhysicalAuthorityDiagnostic:State PhysicalKeyDiagnostic:1,Result,State", "LegacySavedWitness"),
    "forge120-item": ("dev/igs/recovery", 61, "META-INF/mods.toml", "CustodyQualification ForgeItemWitness:Image,Pair,Stack "
                      "ItemCostProof:Observed,Quote,Receipt,Result,State Maria:1", "ForgeItemWitness"),
    "neo121-mixed": ("dev/igs/crates/neowitness", 65, "META-INF/neoforge.mods.toml", COMMON +
                     " ModernMixedWitness ModernSavedWitness:Image,Pair", "ModernSavedWitness"),
}


PHYSICAL_NESTED = {
    "META-INF/jarjar/metadata.json": "b5a285d23d445a9f5ec21579b6b211aa0fcbacfc0439775071deb5566c7d0fdb",
    "META-INF/jarjar/snakeyaml-engine-2.10.jar": "c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37",
}


class Refused(ValueError):
    pass


def expected(profile):
    package, _, resource, families, _ = PROFILES[profile]
    files = {"META-INF/MANIFEST.MF", resource}
    for spec in families.split():
        name, _, nested = spec.partition(":")
        files.add(f"{package}/{name}.class")
        if nested:
            files.update(f"{package}/{name}${x}.class" for x in nested.split(","))
    if profile == "forge120-free-physical-diagnostics":
        files.update(PHYSICAL_NESTED)
    return files


def archive(profile, path):
    wanted = expected(profile)
    dirs = {prefix + "/" for name in wanted for prefix in
            ("/".join(name.split("/")[:i]) for i in range(1, len(name.split("/"))))}
    with ZipFile(path) as z:
        entries = z.infolist()
        names = [e.filename for e in entries]
        if len(set(names)) != len(names):
            raise Refused("duplicate archive entry")
        actual = {e.filename for e in entries if not e.is_dir()}
        if actual != wanted or not set(names) <= wanted | dirs:
            raise Refused(f"wrong package inventory: missing={sorted(wanted - actual)}, unexpected={sorted(set(names) - wanted - dirs)}")
        for name in sorted(actual):
            raw = z.read(name)  # Also validate each CRC, including metadata.
            if name in PHYSICAL_NESTED and hashlib.sha256(raw).hexdigest() != PHYSICAL_NESTED[name]:
                raise Refused("unexpected nested dependency or declaration")
            if not raw:
                raise Refused("empty entry: " + name)
            if name.endswith(".class") and (raw[:4] != b"\xca\xfe\xba\xbe" or
                    len(raw) < 10 or int.from_bytes(raw[6:8], "big") != PROFILES[profile][1]):
                raise Refused("wrong class header or target: " + name)


# Check live call instructions, NOT javap -v constant-pool rows: FART may retain
# unreferenced named constants in a valid SRG class. Scope: item read/count
# contract of the designated witness (not a complete mod or SDK linkage proof).
ITEM = r"net/minecraft/world/item/ItemStack\."
CALL = re.compile(r"^\s*\d+:\s+invoke(?:static|virtual|interface|special)\s+#\d+.*?// (?:InterfaceMethod|Method) " + ITEM + r"([^: ]+):(\S+)", re.M)
LEGACY_NAMES = {"of", "isEmpty", "getCount", "getMaxStackSize", "getItem", "save", "hasTag", "getTag"}


def calls(profile, listing):
    methods = set(CALL.findall(listing))
    names = {name for name, _ in methods}
    if profile == "neo121-mixed":
        required = {("parse", "(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/Tag;)Ljava/util/Optional;"),
                    ("isEmpty", "()Z"), ("getCount", "()I"), ("getMaxStackSize", "()I"),
                    ("getItem", "()Lnet/minecraft/world/item/Item;")}
        wrong = {n for n in names if re.fullmatch(r"m_[0-9]+_", n)}
    else:
        required = {("m_41712_", "(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/item/ItemStack;"),
                    ("m_41619_", "()Z"), ("m_41613_", "()I"), ("m_41741_", "()I"), ("m_41720_", "()Lnet/minecraft/world/item/Item;")}
        wrong = names & LEGACY_NAMES
    if wrong or not required <= methods:
        raise Refused(f"wrong live ItemStack ABI: unexpected={sorted(wrong)}, missing={sorted(required - methods)}")


def witness(profile, path, javap):
    archive(profile, path)
    package, _, _, _, entry = PROFILES[profile]
    if entry:
        name = package.replace("/", ".") + "." + entry
        out = subprocess.check_output([str(javap), "-p", "-c", "-classpath", str(path), name], text=True)
        calls(profile, out)


def stock(path):
    # Missing/unreadable/empty logs fail too. Existing runners separately require
    # a real EULA refusal or (Neo double-owner) the explicit load-time refusal.
    evidence = Path(path).read_bytes()
    if not evidence.strip() or re.search(rb"starting minecraft server|done \(", evidence, re.I):
        raise Refused("empty log or stock reached startup")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    kinds = parser.add_subparsers(dest="kind", required=True)
    log = kinds.add_parser("stock")
    log.add_argument("path", type=Path)
    jar = kinds.add_parser("archive")
    jar.add_argument("profile", choices=PROFILES)
    jar.add_argument("path", type=Path)
    jar.add_argument("--javap", type=Path)
    args = parser.parse_args()
    if args.kind == "stock":
        stock(args.path)
    else:
        if PROFILES[args.profile][4] and not args.javap:
            parser.error("native witness ABI requires the JDK's javap")
        witness(args.profile, args.path, args.javap)
