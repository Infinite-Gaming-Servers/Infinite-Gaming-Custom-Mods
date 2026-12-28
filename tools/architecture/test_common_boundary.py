import contextlib
import io
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

import check_common_boundary as boundary


class CommonBoundaryTest(unittest.TestCase):
    def setUp(self):
        self.workspace = tempfile.TemporaryDirectory()
        self.root = Path(self.workspace.name)
        self.addCleanup(self.workspace.cleanup)
        self.common = self.root/"common.jar"
        self.native = self.root/"native.jar"
        self.class_name = "com/infinitegamingservers/demo/Player.class"
        self.class_bytes = b"\xca\xfe\xba\xbe\x00\x00\x00\x3d"
        self.write(self.common,{self.class_name:self.class_bytes})
        self.write(self.native,{self.class_name:self.class_bytes,"native/Entry.class":self.class_bytes})

    def write(self,path,entries):
        with zipfile.ZipFile(path,"w") as archive:
            for name,data in entries.items():
                archive.writestr(name,data)

    def run_check(self,target=17):
        with patch.object(boundary,"inspect_dependencies",return_value={"java.lang.Object"}),contextlib.redirect_stdout(io.StringIO()):
            boundary.check(Path("jdeps"),self.common,target,[],[self.native])

    def test_embedded_match(self):
        self.run_check()

    def test_missing_common_class(self):
        self.write(self.native,{"native/Entry.class":self.class_bytes})
        with self.assertRaisesRegex(ValueError,"missing or changed"):
            self.run_check()

    def test_changed_common_class(self):
        self.write(self.native,{self.class_name:self.class_bytes+b"changed"})
        with self.assertRaisesRegex(ValueError,"missing or changed"):
            self.run_check()

    def test_java_floor(self):
        self.write(self.common,{self.class_name:b"\xca\xfe\xba\xbe\x00\x00\x00\x41"})
        with self.assertRaisesRegex(ValueError,"exceeds Java 17"):
            self.run_check()

    def test_native_type_in_common(self):
        self.write(self.common,{"net/minecraft/Player.class":self.class_bytes})
        with self.assertRaisesRegex(ValueError,"native class"):
            self.run_check()

    def test_kotlin_metadata_preserved(self):
        self.write(self.common,{self.class_name:self.class_bytes,"META-INF/common.kotlin_module":b"example"})
        with self.assertRaisesRegex(ValueError,"missing or changed"):
            self.run_check()

    def test_duplicate_entries(self):
        with zipfile.ZipFile(self.common,"a") as archive:
            import warnings
            with warnings.catch_warnings():
                warnings.simplefilter("ignore",UserWarning)
                archive.writestr(self.class_name,self.class_bytes)
        with self.assertRaisesRegex(ValueError,"duplicate"):
            self.run_check()

    def test_missing_dependency(self):
        completed=type("Result",(),{"returncode":0,"stdout":"  common.Player -> missing.Type not found\n"})()
        with patch.object(boundary.subprocess,"run",return_value=completed),self.assertRaisesRegex(ValueError,"Unresolved"):
            boundary.inspect_dependencies(Path("jdeps"),self.common,17,[])

    def test_game_dependency(self):
        completed=type("Result",(),{"returncode":0,"stdout":"  common.Player -> net.minecraft.Player native.jar\n"})()
        with patch.object(boundary.subprocess,"run",return_value=completed),self.assertRaisesRegex(ValueError,"references native class"):
            boundary.inspect_dependencies(Path("jdeps"),self.common,17,[])

if __name__=="__main__":
    unittest.main()
