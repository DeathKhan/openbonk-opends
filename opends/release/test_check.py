# SPDX-License-Identifier: GPL-3.0-or-later
import io
from pathlib import Path
import tempfile
import unittest
import zipfile

from check import contents, identity
from notices import DEST, notices, stage

BADGING = """package: name='dev.opends.megabonk' versionCode='3' versionName='0.1.0-alpha.1'
native-code: 'arm64-v8a'
"""
INDEX = {"package": "dev.opends.megabonk", "version_code": 2}


class Preflight(unittest.TestCase):
    def test_manifest(self):
        identity(BADGING, INDEX)
        identity(BADGING, INDEX, version=(3, "0.1.0-alpha.1"))
        for version in ((4, "0.1.0-alpha.1"), (3, "0.1.0-alpha.2")):
            with self.subTest(version=version), self.assertRaises(ValueError):
                identity(BADGING, INDEX, version=version)
        for bad in (BADGING.replace("megabonk", "megabonk.preview"), BADGING.replace("'3'", "'2'"),
                    BADGING + "application-debuggable\n", BADGING.replace("arm64-v8a", "x86_64"),
                    BADGING + "uses-permission: name='android.permission.READ_PHONE_STATE'\n"):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                identity(bad, INDEX)

    def test_notice_roundtrip(self):
        with tempfile.TemporaryDirectory() as tmp:
            stage(Path(tmp))
            root = Path(tmp) / DEST
            files = {p.name:p.read_bytes() for p in root.iterdir()}
            self.assertEqual(files, notices())
            self.assertIn("OpenDS-GPL-3.0.txt", files)
            self.assertIn("DualKit-Apache-2.0.txt", files)
            self.assertTrue(all(0 < len(data) <= 128 * 1024 for data in files.values()))

    def test_prepared_only(self):
        def build(extra=None):
            target = io.BytesIO()
            with zipfile.ZipFile(target, "w") as package:
                for name, data in notices().items():
                    package.writestr("assets/"+DEST+"/"+name, data if extra != "missing" else b"")
                if extra and extra != "missing":
                    package.writestr(*extra)
            return target
        contents(build())
        for extra in ("missing", ("assets/private.openbonk", b"x"),
                      ("classes.dex", b"Lcom/openbonk/dataprep/Example;"),
                      ("classes2.dex", b"Ldev/opends/PanelPreview;")):
            with self.subTest(extra=extra), self.assertRaises(ValueError):
                contents(build(extra))


if __name__ == "__main__":
    unittest.main()
