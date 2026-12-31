#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Run without an emulator. Read private title captures if available."""

import os

os.environ["QT_QPA_PLATFORM"] = "offscreen"
from pathlib import Path
import json
import struct
import tempfile
import unittest
from unittest.mock import patch
from PIL import Image

import dashboard as d
import sources as s
import title_inspector as title


class Sources(unittest.TestCase):
    @patch("sources.command", return_value=b"Wrong_Device\nOK\n")
    def test_rejects_mismatched_avd_before_input(self, cmd):
        for mode in ("live", "panel", "android"):
            with self.assertRaises(RuntimeError):
                s.adb(mode, "shell", "input", "tap", "10", "20")
        self.assertEqual(
            [c.args[0][2] for c in cmd.call_args_list], ["emulator-5584", "emulator-5584", "emulator-5586"]
        )
        for c in cmd.call_args_list:
            self.assertEqual(c.args[0][3:], ["emu", "avd", "name"])

    @patch("sources.adb")
    def test_android_pixel_and_panel_bounds(self, adb):
        adb.return_value = struct.pack("<IIII", 8, 3, 1, 1) + bytes((56, 14, 93, 255)) * 24
        image = s.screencap("panel")
        self.assertEqual(image.getpixel((3, 2)), (56, 14, 93))
        left, right = s.split(image)
        self.assertEqual(left.size, (4, 3))
        self.assertIsNone(s.split(right)[0])
        adb.return_value = adb.return_value[:-4]
        with self.assertRaises(RuntimeError):
            s.screencap("panel")

    def test_replay_mapping(self):
        self.assertEqual(s.scene_of({"scene": "TITLE", "reference": 12}), "Quests")
        self.assertEqual(s.scene_of({"scene": "HEROES"}), "Characters")
        self.assertEqual(s.scene_of({"scene": "REPORT"}), "Report")
        self.assertEqual(s.scene_of({"scene": "", "page": 4}), "History")
        self.assertEqual(s.scene_of({"scene": "", "page": 0, "combatScene": 1}), "Boss")
        self.assertEqual(s.scene_of({"scene": "Megabonk", "live": True}), "Title")
        self.assertEqual(s.scene_of({"scene": "Stage and tier", "live": True}), "Stage")
        self.assertEqual(s.scene_of({"scene": "", "page": 3}), "Gear")

    @patch("sources.state", return_value={"live": True})
    @patch("sources.adb")
    def test_preview_presets_never_drive_unity(self, adb, state):
        with self.assertRaises(RuntimeError):
            s.preset("Title")
        adb.assert_not_called()

    def test_comparison_round_trip(self):
        img = Image.new("RGB", (8, 5), (22, 44, 88))
        other = Image.new("RGB", (8, 5), (21, 44, 200))
        self.assertEqual(s.difference(img, other).getpixel((7, 4)), (3, 0, 255))
        self.assertIsNone(s.difference(img, Image.new("RGB", (4, 5))))
        with tempfile.TemporaryDirectory() as temp, patch.object(s, "OUT", Path(temp)):
            folder = s.save("Map", [img, other, None, other], {"text": "</pre><script>"}, "panel")
            self.assertEqual(s.load(folder)[1][3].getpixel((0, 0)), (21, 44, 200))
            report = s.report(folder).read_text()
            self.assertIn("&lt;script&gt;", report)
            self.assertIn("No matching capture", report)
            self.assertTrue((folder / "Upper-difference.png").is_file())

    def test_no_reference_on_unknown_scene(self):
        self.assertEqual(s.archive("unknown"), [None] * 4)

    def test_real_title_handoff_when_available(self):
        runs = [p.parent for p in (s.OUT / "captures").glob("title-*/result.json")]
        if not runs or not (s.DATA / "opends-first-menu-top.png").exists():
            self.skipTest("Run the live title check and provide a fresh Play capture")
        for root in runs:
            for name, visible in [("dual", False), ("fallback", True), ("reconnected", False)]:
                with self.subTest(run=root.name, view=name):
                    self.assertEqual(title.play_overlap(s.picture(root / (name + ".png"))) >= 0.55, visible)


class Window(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.app = d.QApplication.instance() or d.QApplication([])
        cls.app.setStyle("Fusion")
        cls.app.setStyleSheet((d.HERE / "theme.qss").read_text())

    def setUp(self):
        self.window = d.Studio("archive", offline=True)
        self.window.resize(1080, 720)
        self.window.show()
        self.app.processEvents()

    def tearDown(self):
        self.window.close()

    def test_live_scenario_controls(self):
        w = self.window
        w.change("live")
        w.update_metadata(dict(live=True, scene="Megabonk", buttons=[]))
        self.assertTrue(w.title_preview.isVisible())
        self.assertEqual(
            [w.title_preview.itemData(i) for i in range(4)], ["saved", "fresh", "leaderboard", "progressed"]
        )
        self.assertFalse(w.trigger.isVisible())
        w.update_metadata(dict(live=True, scene="", buttons=[]))
        self.assertFalse(w.title_preview.isVisible())
        self.assertTrue(w.trigger.isVisible())
        self.assertEqual(
            [w.scenario.itemData(i) for i in range(w.scenario.count())],
            ["levelup", "chest", "merchant", "banish", "shrine", "greed", "random", "balance",
             "normal", "evil", "crypt", "ghost", "microwave", "queue", "bench", "crowd", "boss"],
        )

    def test_picture_modes_and_zoom(self):
        w = self.window
        for view, count in ((0, 4), (1, 2), (2, 2)):
            w.set_view(view)
            self.assertEqual(sum(t.isVisible() for t in w.tiles), count)
        w.zoom(3)
        self.assertTrue(w.tiles[3].isVisible())
        self.assertEqual(sum(t.isVisible() for t in w.tiles), 1)
        w.zoom(3)
        self.assertEqual(sum(t.isVisible() for t in w.tiles), 2)
        w.inspect.click()
        self.assertTrue(w.detail.isVisible())

    def test_baseline_stays_frozen_across_changes(self):
        w = self.window
        w.images = [None, Image.new("RGB", (30, 22), "red"), None, None]
        w.render()
        w.pin.click()
        w.images[1] = Image.new("RGB", (30, 22), "white")
        self.assertEqual(w.comparison()[0].getpixel((0, 0)), (255, 0, 0))
        self.assertEqual(w.comparison()[1].getpixel((0, 0)), (255, 255, 255))
        w.pin.click()
        self.assertIsNone(w.comparison()[0])

    def test_replay_navigation_without_emulator(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            events = []
            for i in (1, 2):
                events.append(json.dumps(dict(action="#M", step=i, after={"page": 0}, error=None)))
                Image.new("RGB", (128, 48)).save(root / f"map-{i:02}.png")
            (root / "map.jsonl").write_text("\n".join(events))
            w = self.window
            w.folder = root
            w.change("trace")
            self.assertEqual(w.images[2].size, (64, 48))
            w.step(1)
            self.assertEqual(w.position.text(), "2 / 2")
            w.step(-1)
            self.assertEqual(w.position.text(), "1 / 2")
            self.assertFalse(w.accepts_input())


if __name__ == "__main__":
    unittest.main(verbosity=2)
