"""Recheck privately built archives and inert negative controls. GPL-3.0-only."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile
import warnings

from crates_boundaries import PROFILES, Refused, archive, calls, stock, witness


def verify(custody, browser, planner, javap):
    passed = 0

    def ok(label, f):
        nonlocal passed
        f()
        passed += 1
        print(f"PASS QG{passed:02} {label}")

    def no(label, f, error=Refused):
        def test():
            try:
                f()
            except error:
                return
            raise AssertionError("accepted " + label)
        ok(label, test)

    mixed = "forge119-mixed"
    physical = "forge120-free-physical-diagnostics"
    archives = {}
    for p in PROFILES:
        basename = "candidate-a.jar" if p == "forge120-item" else "witness-a.jar"
        path = planner if p == "offer-planner" else custody / p / "build" / basename
        archives[p] = path
        ok("real reviewed package: " + p, lambda: witness(p, path, javap))

    for p in ("forge119", "forge120", "neo/single-owner", "neo/double-owner"):
        loader, _, scope = p.partition("/")
        suffix = "-" + scope if scope else ""
        log = browser / loader / "proofs" / ("local-stock" + suffix + ".log")
        ok("actual archived stock output has no startup marker: " + p, lambda: stock(log))

    # These negatives use real independently built QA/development artifacts.
    for p in (mixed, physical, "forge120-item", "neo121-mixed"):
        path = custody / p / "build" / ("test-srg.jar" if p == "forge120-item" else "witness-test.jar")
        no("separate QA archive rejected as " + p, lambda: archive(p, path))
    for p in (mixed, "forge120-item"):
        named = custody / p / "build" / "named.jar"
        # The package must pass before the wrong namespace is specifically refused.
        archive(p, named)
        no("named compiler input cannot pass as SRG: " + p, lambda: witness(p, named, javap))
    no("one version's physical companion cannot substitute for base mixed", lambda: archive(mixed, archives[physical]))

    with TemporaryDirectory() as tmp:
        t = Path(tmp)
        def altered(label, profile, extras=(), omit=()):
            path = t / "case.jar"
            with ZipFile(archives[profile]) as src, ZipFile(path, "w") as out:
                for entry in src.infolist():
                    if entry.filename not in omit:
                        out.writestr(entry, src.read(entry))
                with warnings.catch_warnings():
                    warnings.simplefilter("ignore", UserWarning)  # duplicate-name test below
                    for name, data in extras:
                        out.writestr(name, data)
            no(label, lambda: archive(profile, path))

        altered("new nested test under an approved family", "offer-planner",
                [("dev/igs/recovery/NativeOfferPlanner$Test.class", b"unused")])
        altered("undeclared root Minecraft class in planner", "offer-planner",
                [("net/minecraft/world/item/ItemStack.class", b"unused")])
        altered("duplicate manifest despite otherwise identical inventory", mixed, [("META-INF/MANIFEST.MF", b"duplicate")])
        altered("loader descriptor cannot disappear", mixed, omit=["META-INF/mods.toml"])
        altered("SQL cannot ship with the isolated planner", "offer-planner", [("schema.sql", b"fixture")])
        altered("GPL notice required in isolated planner", "offer-planner", omit=["COPYING"])
        key = "dev/igs/crates/forgewitness/FreeQuote.class"
        with ZipFile(archives[mixed]) as z:
            original = z.read(key)
        altered("wrong bytecode target in otherwise recognized class", mixed,
                [(key, original[:6] + bytes([0, 65]) + original[8:])], [key])
        native = "META-INF/jarjar/snakeyaml-engine-2.10.jar"
        altered("changed nested dependency not accepted by filename", physical, [(native, b"fixture")], [native])
        for label, sample in (("startup", "Starting minecraft server version"),
                              ("ready", 'Done (1.23s)!'), ("empty", "  \n")):
            log = t / "log"
            log.write_text(sample)
            no(label + " is not pre-EULA-only evidence", lambda: stock(log))
        no("missing evidence never equals no-startup evidence", lambda: stock(t / "not-produced.log"), FileNotFoundError)

    # Match executed instructions and descriptors, not FART's unused pool constants.
    import subprocess
    name = "dev.igs.crates.forgewitness.LegacySavedWitness"
    base = subprocess.check_output([str(javap), "-p", "-c", "-classpath", str(archives[mixed]), name], text=True)
    wrong = "net/minecraft/world/item/ItemStack.getCount:()I"
    ok("unused named pool row does not invalidate legal SRG", lambda: calls(mixed, base + "\n#123 = Methodref // " + wrong))
    no("single live named invocation not masked by valid SRG elsewhere", lambda: calls(mixed, base + "\n42: invokevirtual #123 // Method " + wrong))
    no("right SRG name with wrong descriptor does not count", lambda: calls(mixed, base.replace("m_41613_:()I", "m_41613_:()J")))
    no("a constant-pool list alone cannot prove native namespace", lambda: calls(mixed, "#4 = Methodref // " + wrong))
    print(f"{passed} distinct package/evidence checks passed; no game, SQL or release run.")


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__)
    for key in ("custody", "browser", "planner", "javap"):
        ap.add_argument("--" + key, required=True, type=Path)
    verify(**vars(ap.parse_args()))
