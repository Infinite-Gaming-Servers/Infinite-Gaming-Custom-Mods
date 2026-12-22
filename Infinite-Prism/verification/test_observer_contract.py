"""Registration tests; run with Python 3.11+. No Minecraft, SQL, or Gradle required."""
import json
import unittest
from pathlib import Path

from observer_contract import ENTRYPOINTS, exact_list, manifest_configs, validate_observers

ROOT = Path(__file__).resolve().parents[1]
SHARED = ROOT / "shared/Infinite-Prism"
FABRIC = ROOT / "Fabric/Infinite-Prism/1.21.1/src/main/resources"
CORE = SHARED / "common/src/main/resources"
NATIVE = SHARED / "snowfade-loader/src/main/resources"
ACTIVITY = "infinite_prism.activity.mixins.json"
NATURAL = "infinite_prism.natural.mixins.json"
SNOW = "infinite_prism.snowform.mixins.json"
BASE = "infinite_prism.mixins.json"
CROP = "infinite_prism.crop-loader.mixins.json"


def resources(fabric):
    directories = [CORE, FABRIC if fabric else NATIVE]
    docs = {p.name: json.loads(p.read_text()) for d in directories for p in d.glob("*.mixins.json")}
    # Class paths stand in for the ZIP directory only. Real binaries are checked by check-distribution.py.
    entries = {(cfg["package"] + "." + c).replace(".", "/") + ".class"
               for cfg in docs.values() for c in cfg["server"]}
    return docs, entries


class Contract(unittest.TestCase):
    def setUp(self):
        self.meta = json.loads((FABRIC / "fabric.mod.json").read_text())
        self.docs, self.entries = resources(True)
        self.configs = self.meta["mixins"]

    def verify(self):
        return validate_observers("fabric", self.configs, self.docs.__getitem__, self.entries)

    def test_fabric_source_registration(self):
        self.assertIsNone(self.verify())

    def test_server_entrypoints(self):
        self.assertTrue(exact_list(self.meta["entrypoints"]["server"], ENTRYPOINTS))

    def test_substituted_entrypoint(self):
        altered = list(self.meta["entrypoints"]["server"])
        altered[0] = "com.infinitegamingservers.prism.Prism"
        self.assertFalse(exact_list(altered, ENTRYPOINTS))

    def test_exact_game_dependency(self):
        self.assertEqual("1.21.1", self.meta["depends"]["minecraft"])

    def test_no_mixins(self):
        self.configs.clear()
        self.assertIsNotNone(self.verify())

    def test_lost_activity_config(self):
        self.configs.remove(ACTIVITY)
        self.assertIsNotNone(self.verify())

    def test_duplicate_config(self):
        self.configs.append(SNOW)
        self.assertIsNotNone(self.verify())

    def test_incomplete_snow_pair(self):
        self.docs[SNOW]["server"].remove("SnowFormResultMixin")
        self.assertIsNotNone(self.verify())

    def test_wrong_side(self):
        self.docs[NATURAL]["client"] = [self.docs[NATURAL]["server"].pop()]
        self.assertIsNotNone(self.verify())

    def test_wrong_package(self):
        self.docs[ACTIVITY]["package"] += ".other"
        self.assertIsNotNone(self.verify())

    def test_optional_config(self):
        self.docs[BASE]["required"] = False
        self.assertIsNotNone(self.verify())

    def test_optional_injection(self):
        self.docs[NATURAL]["injectors"]["defaultRequire"] = 0
        self.assertIsNotNone(self.verify())

    def test_no_class_for_registered_observer(self):
        self.entries.remove("com/infinitegamingservers/prism/mixin/BucketNativeMixin.class")
        self.assertIsNotNone(self.verify())

    def test_duplicated_observer(self):
        self.docs[ACTIVITY]["server"].append("SignPacketMixin")
        self.assertIsNotNone(self.verify())

    def test_native_source_registration(self):
        docs, entries = resources(False)
        self.assertIsNone(validate_observers("neoforge", list(docs), docs.__getitem__, entries))

    def test_missing_forge_crop_commit(self):
        docs, entries = resources(False)
        docs[CROP]["server"].clear()
        self.assertIsNotNone(validate_observers("forge120", list(docs), docs.__getitem__, entries))

    def test_fabric_hook_on_native_loader(self):
        docs, entries = resources(False)
        docs[CROP]["server"] = ["CropCommitMixin"]
        self.assertIsNotNone(validate_observers("forge119", list(docs), docs.__getitem__, entries))

    def test_folded_manifest(self):
        self.assertEqual(["a", "bc"], manifest_configs(b"Manifest-Version: 1.0\r\nMixinConfigs: a,b\r\n c\r\n\r\n"))

    def test_named_manifest_section_is_not_registration(self):
        self.assertEqual([], manifest_configs(b"Manifest-Version: 1.0\n\nName: mod.class\nMixinConfigs: a,b\n"))

    def test_duplicate_manifest_attribute(self):
        self.assertEqual([], manifest_configs(b"MixinConfigs: a\nMixinConfigs: b\n"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
