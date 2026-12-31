#!/usr/bin/env python3
"""Exercise update and APK policy without distributing an APK or a release key."""
import importlib.util
import io
import zipfile
import struct
import tempfile
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

TOOLS = Path(__file__).resolve().parents[2] / 'tools'
sys.path.insert(0, str(TOOLS))
import audit_opends as audit
sys.path.insert(0,str(TOOLS.parent / "opends"))
import panel_art
spec = importlib.util.spec_from_file_location('updates', TOOLS / 'update-android-manifest.py')
updates = importlib.util.module_from_spec(spec)
spec.loader.exec_module(updates)


class ReleaseTest(unittest.TestCase):
    def test_names(self):
        audit.check_names([audit.LIB, 'classes.dex'])
        for bad in ['a.apk','a.obb','../other','assets/openbonk-diagnostic/marker','lib/arm64-v8a/libthor.so',
                    'other/libbonkopt.so','assets/Megabonk_Data/file','saves/progression.json',
                    'assets/opends/game/MinimapBorder.png','assets/thor/CompassN.png',
                    'assets/map-once.png','assets/map-once.txt','assets/map-mask.png']:
            with self.assertRaises(ValueError, msg=bad):
                audit.check_names([bad])
        with self.assertRaises(ValueError):
            audit.check_names([audit.LIB, audit.LIB])

    def test_optional_private_art(self):
        with tempfile.TemporaryDirectory() as tmp:
            textures = Path(tmp) / 'Texture2D'
            output = Path(tmp) / 'art'
            self.assertEqual([], panel_art.stage(textures, output))
            self.assertFalse(output.exists())
            textures.mkdir()
            header = b'\x89PNG\r\n\x1a\n' + struct.pack('>I4sII',13,b'IHDR',256,256)
            ring = textures / 'MinimapBorder.png'
            ring.write_bytes(header)
            (textures / 'Unknown.png').write_bytes(header)
            (textures / 'MyButtonNew.png').symlink_to(ring)
            self.assertEqual([ring.name], panel_art.stage(textures, output))
            self.assertEqual(header, (output / ring.name).read_bytes())
            self.assertEqual([ring.name], [x.name for x in output.iterdir()])
            for bad in (b'', header[:19], header[:-1]+b'1'):
                ring.write_bytes(bad)
                with self.assertRaises(ValueError):
                    panel_art.stage(textures, output)

    def test_packaged_fonts(self):
        fonts = TOOLS.parent / 'docs/fonts'
        def check(skip=None, replace=None):
            with zipfile.ZipFile(io.BytesIO(), 'w') as package:
                for name in ('alagard.ttf', 'ALAGARD.txt', 'jersey-10.ttf', 'OFL.txt'):
                    if name != skip:
                        data = (fonts / name).read_bytes()
                        if name == replace:
                            data = b'?' + data[1:]
                        package.writestr('assets/opends/' + name, data)
                audit.check_fonts(package)
        check()
        with self.assertRaisesRegex(ValueError, 'ALAGARD.txt'):
            check(skip='ALAGARD.txt')
        with self.assertRaisesRegex(ValueError, 'alagard.ttf'):
            check(replace='alagard.ttf')

    def test_linkage(self):
        audit.check_linkage(audit.MIGRATION, 'classes.dex')
        for name in audit.FORBIDDEN:
            for encoding in ('utf-8','utf-16le'):
                with self.assertRaises(ValueError):
                    audit.check_linkage(name.decode().encode(encoding), 'classes.dex')

    def test_signer(self):
        with patch.object(updates,'RELEASE_CERTIFICATE','a'*64), patch.object(updates.subprocess,'check_output') as call:
            call.return_value='Signer #1 certificate SHA-256 digest: '+'a'*64
            updates.verify_release_signer('candidate.apk','apksigner',None)
            call.return_value='Signer #1 certificate SHA-256 digest: '+'b'*64
            with self.assertRaises(ValueError):
                updates.verify_release_signer('candidate.apk','apksigner',None)

    def test_update_channel(self):
        tag='v1.2.3'
        url='https://github.com/DeathKhan/openbonk-opends/releases/download/'+tag+'/OpenBonk-OpenDS.apk'
        asset={'name':'OpenBonk-OpenDS.apk','digest':'sha256:'+'a'*64,'size':42,'url':url}
        self.assertEqual('dev.opends.megabonk',updates.manifest(tag,20,asset,42,'a'*64)['package'])
        for key,value in [('name','Other.apk'),('url',url.replace('DeathKhan','another')),('size',1),('digest','')]:
            with self.assertRaises(ValueError):
                updates.manifest(tag,20,{**asset,key:value},42,'a'*64)


if __name__ == '__main__':
    unittest.main()
