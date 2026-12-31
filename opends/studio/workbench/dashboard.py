# SPDX-License-Identifier: GPL-3.0-or-later
"""Native studio window. Capture and input run independently of the Qt event loop."""

from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import subprocess
import sys
import time

from PIL.ImageQt import ImageQt
from PySide6.QtCore import Qt, Signal, QObject, QTimer, QPoint, QRect, QEvent, QUrl
from PySide6.QtGui import QPainter, QColor, QPixmap, QIcon, QDesktopServices
from PySide6.QtWidgets import (
    QApplication,
    QMainWindow,
    QWidget,
    QLabel,
    QFrame,
    QListWidget,
    QPushButton,
    QComboBox,
    QHBoxLayout,
    QVBoxLayout,
    QGridLayout,
    QPlainTextEdit,
    QSlider,
)
import sources as src
from controller import Pads
import title_inspector

HERE = Path(__file__).resolve().parent
MODES = {
    "panel": "Panel preview",
    "live": "Live Unity",
    "android": "Android player",
    "archive": "Recorded screens",
    "trace": "Replay tests",
    "history": "Saved captures",
}
LABELS = {
    "Title": "Main menu",
    "Progressed": "Later menu",
    "Run": "Run stats",
    "Upgrade": "Level up",
    "Reward": "Chest reward",
    "Report": "Run report",
    "Boss": "Boss fight",
}
ARROWS = {
    "Left": "DPAD_LEFT",
    "Right": "DPAD_RIGHT",
    "Up": "DPAD_UP",
    "Down": "DPAD_DOWN",
    "Return": "BUTTON_A",
    "Enter": "BUTTON_A",
    "Escape": "BUTTON_B",
    "Backspace": "BACK",
    "PageUp": "BUTTON_L1",
    "PageDown": "BUTTON_R1",
    "Plus": "PLUS",
    "Minus": "MINUS",
}


def widget(cls, name=""):
    w = cls()
    if name:
        w.setObjectName(name)
    return w


def layout(container, horizontal=False, margin=0, spacing=8):
    row = QHBoxLayout(container) if horizontal else QVBoxLayout(container)
    row.setContentsMargins(*([margin] * 4 if isinstance(margin, int) else margin))
    row.setSpacing(spacing)
    return row


def label(text, name=""):
    w = widget(QLabel, name)
    w.setTextFormat(Qt.PlainText)
    w.setText(text)
    return w


def button(text, action, kind="", check=False):
    w = widget(QPushButton, kind)
    w.setText(text)
    w.setCheckable(check)
    w.clicked.connect(lambda checked: action())
    w.setCursor(Qt.PointingHandCursor)
    w.setFocusPolicy(Qt.NoFocus)
    return w


class Screen(QWidget):
    gesture = Signal(int, object)
    zoom = Signal(int)

    def __init__(self, index):
        super().__init__()
        self.index = index
        self.pic = None
        self.empty = "No capture available"
        self.dest = QRect()
        self.down = None
        self.bounds = []
        self.setMinimumSize(50, 55)
        self.setToolTip("Right-click to enlarge or restore")

    def update_image(self, image, empty):
        self.empty = empty
        self.pic = QPixmap.fromImage(ImageQt(image)) if image else None
        self.update()

    def paintEvent(self, event):
        p = QPainter(self)
        p.fillRect(self.rect(), QColor("#0d1012"))
        if not self.pic:
            p.setPen(QColor("#9ca9ad"))
            p.drawText(self.rect(), Qt.AlignCenter, self.empty)
        else:
            size = self.pic.size().scaled(self.size(), Qt.KeepAspectRatio)
            self.dest = QRect(QPoint(), size)
            self.dest.moveCenter(self.rect().center())
            p.setRenderHint(QPainter.SmoothPixmapTransform)
            p.drawPixmap(self.dest, self.pic)
            if self.bounds:
                p.save()
                p.translate(self.dest.topLeft())
                p.setClipRect(0, 0, size.width(), size.height())
                sx = size.width() / self.pic.width()
                sy = size.height() / self.pic.height()
                for item in self.bounds:
                    x, y, r, b = item["bounds"]
                    if x >= self.pic.width():
                        x -= self.pic.width()
                        r -= self.pic.width()
                    p.setPen(QColor("#71f3c8" if item["enabled"] else "#dfad74"))
                    p.drawRect(int(sx * x), int(sy * y), int((r - x) * sx), int((b - y) * sy))
                p.restore()

    def position(self, event):
        pt = event.position().toPoint()
        if self.pic and self.dest.contains(pt):
            return (
                (pt.x() - self.dest.x()) * self.pic.width() // self.dest.width(),
                (pt.y() - self.dest.y()) * self.pic.height() // self.dest.height(),
            )

    def mousePressEvent(self, event):
        if event.button() == Qt.RightButton:
            self.zoom.emit(self.index)
            return
        self.down = self.position(event)
        self.start = time.monotonic()

    def mouseReleaseEvent(self, event):
        pos = self.position(event)
        if self.down and pos:
            self.gesture.emit(self.index, (*self.down, *pos, int((time.monotonic() - self.start) * 1000)))
        self.down = None

    def wheelEvent(self, event):
        if self.index == 3:
            self.gesture.emit(self.index, "BUTTON_R1" if event.angleDelta().y() > 0 else "BUTTON_L1")


class Reply(QObject):
    done = Signal(object, object, object)


class Studio(QMainWindow):
    def __init__(self, mode="panel", folder=None, offline=False, attach=False):
        super().__init__()
        self.setWindowTitle("OpenDS Studio")
        self.setWindowIcon(QIcon(str(HERE / "studio.svg")))
        self.resize(1430, 962)
        self.setMinimumSize(940, 660)
        self.jobs = ThreadPoolExecutor(max_workers=3)
        self.inputs = ThreadPoolExecutor(max_workers=1)
        self.reply = Reply()
        self.reply.done.connect(self.complete)
        self.pending = set()
        self.session = 0
        self.child = None
        self.stopping = False
        self.mode = None
        self.folder = folder
        self.offline = offline
        self.attach = attach
        self.last_state = 0
        self.last_capture = 0
        self.scene = "Title"
        self.ready = False
        self.last_pid = None
        self.zoomed = None
        self.view = 0
        self.baseline = None
        self.images = [None] * 4
        self.data = {}
        self.rows = []
        self.held = set()
        self.pad = Pads()
        self.make_ui()
        self.mode_list.setCurrentIndex(list(MODES).index(mode))
        self.mode_list.currentIndexChanged.connect(lambda i: self.change(list(MODES)[i]))
        self.change(mode)
        self.clock = QTimer(self)
        self.clock.timeout.connect(self.tick)
        self.clock.start(33)
        self.step_clock = QTimer(self)
        self.step_clock.timeout.connect(lambda: self.step(1))
        self.step_clock.setInterval(1050)
        self.keys = QTimer(self)
        self.keys.timeout.connect(self.gamepad)
        self.keys.start(20)
        QApplication.instance().installEventFilter(self)

    def make_ui(self):
        root = widget(QWidget, "content")
        self.setCentralWidget(root)
        body = layout(root, True, 0, 0)
        rail = widget(QFrame, "rail")
        rail.setFixedWidth(216)
        body.addWidget(rail)
        side = layout(rail, False, (13, 16, 13, 14), 10)
        mark = QWidget()
        row = layout(mark, True, 0, 8)
        logo = QLabel()
        logo.setPixmap(self.windowIcon().pixmap(30, 30))
        row.addWidget(logo)
        row.addWidget(label("OpenDS Studio", "brand"), 1)
        side.addWidget(mark)
        self.mode_list = QComboBox()
        self.mode_list.addItems(list(MODES.values()))
        side.addWidget(self.mode_list)
        self.mode_info = label("", "muted")
        self.mode_info.setWordWrap(True)
        side.addWidget(self.mode_info)
        self.list_title = label("Scenes", "muted")
        side.addWidget(self.list_title)
        self.scenes = QListWidget()
        self.scenes.setHorizontalScrollBarPolicy(Qt.ScrollBarAlwaysOff)
        self.scenes.itemClicked.connect(lambda _: self.choose(self.scenes.currentRow()))
        self.scenes.itemActivated.connect(lambda _: self.choose(self.scenes.currentRow()))
        side.addWidget(self.scenes, 1)
        self.profile_label = label("Unity save", "muted")
        self.profile = QComboBox()
        root = Path(os.environ.get("OPENDS_STUDIO_ROOT", src.BUILD / "studio-linux")) / "profile"
        self.profile.addItem("Default", "default")
        for folder in sorted(root.glob("*")):
            if folder.is_dir() and folder.name != "default":
                self.profile.addItem(folder.name, folder.name)
        self.profile.addItem("New save", None)
        self.profile.setCurrentIndex(
            max(0, self.profile.findData(os.environ.get("OPENDS_PROFILE", "default")))
        )
        side.addWidget(self.profile_label)
        side.addWidget(self.profile)
        self.title_preview_label = label("Temporary title preview", "muted")
        self.title_preview = QComboBox()
        for name, command in (
            ("Use save", "saved"),
            ("Fresh", "fresh"),
            ("Leaderboard", "leaderboard"),
            ("Progressed", "progressed"),
        ):
            self.title_preview.addItem(name, command)
        self.title_preview.setToolTip("Preview menu unlocks without changing the save.")
        self.title_preview.activated.connect(lambda i: self.live_scenario(self.title_preview.itemData(i)))
        self.previous_preview = 0
        side.addWidget(self.title_preview_label)
        side.addWidget(self.title_preview)
        self.scenario = QComboBox()
        for name, command in (
            ("Level up", "levelup"),
            ("Chest", "chest"),
            ("Merchant", "merchant"),
            ("Banish", "banish"),
            ("Moai shrine", "shrine"),
            ("Greed shrine", "greed"),
            ("Random stats", "random"),
            ("Balance shrine", "balance"),
            ("Paid chest", "normal"),
            ("Evil chest", "evil"),
            ("Crypt chest", "crypt"),
            ("Ghost chest", "ghost"),
            ("Microwave", "microwave"),
            ("Chest then level up", "queue"),
            ("Benchmark • current scene", "bench"),
            ("Benchmark • crowd", "crowd"),
            ("Benchmark • crowd and boss", "boss"),
        ):
            self.scenario.addItem(name, command)
        self.trigger = button("Trigger during run", self.live_scenario)
        self.notice = label("", "muted")
        self.notice.setWordWrap(True)
        side.addWidget(self.scenario)
        side.addWidget(self.trigger)
        side.addWidget(self.notice)
        self.toggle_display = button("Disconnect lower screen", self.change_display)
        side.addWidget(self.toggle_display)
        self.pin = button("Pin current OpenDS", self.pin_frame, "quiet", True)
        side.addWidget(self.pin)
        self.check = button("Run panel checks", self.run_tests, "quiet")
        side.addWidget(self.check)
        self.inspect = button("Inspect state", self.inspect_toggle, "quiet", True)
        side.addWidget(self.inspect)
        side.addWidget(button("Open capture folder", self.open_folder, "quiet"))
        center = QWidget()
        body.addWidget(center, 1)
        stack = layout(center, False, 0, 0)
        head = widget(QWidget, "head")
        row = layout(head, True, (20, 12, 18, 12), 6)
        self.title = label("Main menu", "name")
        row.addWidget(self.title, 1)
        self.tabs = []
        for i, text in enumerate(["Side by side", "OpenDS", "Difference"]):
            tab = button(text, lambda i=i: self.set_view(i), check=True)
            self.tabs.append(tab)
            row.addWidget(tab)
        row.addSpacing(12)
        self.snap = button("Capture", self.snapshot, "primary")
        row.addWidget(self.snap)
        stack.addWidget(head)
        area = QWidget()
        stack.addWidget(area, 1)
        center_row = layout(area, True, 0, 0)
        canvas = QWidget()
        center_row.addWidget(canvas, 1)
        grid = QGridLayout(canvas)
        grid.setContentsMargins(16, 12, 16, 12)
        grid.setHorizontalSpacing(14)
        grid.setVerticalSpacing(8)
        self.grid = grid
        self.names = []
        self.enlarge = []
        self.tiles = []
        self.screens = []
        self.captions = []
        for i in range(2):
            title = label(["OpenBonkDS", "OpenDS"][i], "name")
            grid.addWidget(title, 0, i)
            self.names.append(title)
            grid.setColumnStretch(i, 1)
        for i in range(4):
            tile = QWidget()
            column = layout(tile, False, 0, 0)
            caption = label("", "strip")
            strip = widget(QWidget, "head")
            bar = layout(strip, True, 0, 0)
            bar.addWidget(caption, 1)
            expand = button("Enlarge", lambda i=i: self.zoom(i), "quiet")
            self.enlarge.append(expand)
            bar.addWidget(expand)
            column.addWidget(strip)
            image = Screen(i)
            image.gesture.connect(self.gesture)
            image.zoom.connect(self.zoom)
            column.addWidget(image, 1)
            self.tiles.append(tile)
            self.captions.append(caption)
            self.screens.append(image)
            grid.addWidget(tile, 1 + i // 2, i % 2)
        self.detail = QPlainTextEdit()
        self.detail.setReadOnly(True)
        self.detail.setMaximumWidth(345)
        self.detail.hide()
        center_row.addWidget(self.detail)
        self.transport = QWidget()
        row = layout(self.transport, True, (16, 4, 16, 8))
        self.step_back = button("Previous", lambda: self.step(-1))
        row.addWidget(self.step_back)
        self.play = button("Play", self.play_pause, check=True)
        row.addWidget(self.play)
        self.step_fwd = button("Next", lambda: self.step(1))
        row.addWidget(self.step_fwd)
        self.slider = QSlider(Qt.Horizontal)
        self.slider.valueChanged.connect(self.choose)
        row.addWidget(self.slider, 1)
        self.position = label("", "muted")
        row.addWidget(self.position)
        stack.addWidget(self.transport)
        footer = widget(QWidget, "foot")
        bar = layout(footer, True, (16, 9, 16, 9))
        self.status = label("", "muted")
        self.status.setMinimumWidth(40)
        self.status.setWordWrap(True)
        bar.addWidget(self.status, 1)
        self.reset = button("Reset scene", self.reset_scene)
        bar.addWidget(self.reset)
        stack.addWidget(footer)
        self.set_view(0)

    def launch(self, key, fn, callback=None, inputs=False):
        if key and key in self.pending:
            return
        if key:
            self.pending.add(key)
        session = self.session

        def job():
            try:
                result = fn() if session == self.session else None
            except Exception as e:
                result = e
            self.reply.done.emit((key, session), result, callback)

        (self.inputs if inputs else self.jobs).submit(job)

    def complete(self, job, result, callback):
        key, session = job
        self.pending.discard(key)
        if session != self.session:
            return
        if isinstance(result, Exception):
            if key in ("scenario", "display"):
                if key == "scenario":
                    self.title_preview.setCurrentIndex(self.previous_preview)
                self.notify(str(result))
            else:
                self.status.setText(str(result)[:160])
        elif callback:
            callback(result)

    def change(self, mode):
        if self.mode == mode:
            return
        self.release_keys()
        if self.child and self.child.poll() is None and self.mode == "live":
            # live.sh owns the forward and both processes. Wait for its cleanup
            # instead of racing a new preview install against wm size/force-stop.
            if not self.stopping:
                self.stopping = True
                self.mode_list.setEnabled(False)
                self.ready = False
                self.status.setText("Closing the Unity session…")
                self.child.terminate()
            QTimer.singleShot(150, lambda: self.change(mode))
            return
        self.stopping = False
        self.mode_list.setEnabled(True)
        self.child = None
        self.session += 1
        self.mode = mode
        self.ready = False
        self.last_pid = None
        self.images = [None] * 4
        self.data = {}
        self.rows = []
        self.status.setText("")
        self.scenes.clear()
        self.toggle_display.setVisible(mode == "android")
        self.check.setVisible(mode == "panel")
        self.check.setEnabled(mode == "panel" and not self.offline)
        for w in (self.profile_label, self.profile):
            w.setVisible(mode in ("panel", "archive") and not self.attach)
        self.title_preview_label.hide()
        self.title_preview.hide()
        self.title_preview.setCurrentIndex(0)
        self.previous_preview = 0
        self.scenario.setVisible(mode == "live")
        self.trigger.setVisible(mode == "live")
        self.notice.clear()
        self.notice.setVisible(False)
        self.mode_info.setText(
            {
                "panel": "Recorded top screens. Both lower panels use sample game data.",
                "live": "Click the lower panel or control Unity above. Select a matching reference at left.",
                "android": "Both screens come from the Android emulator. Select a reference scene to compare.",
                "archive": "Paired screenshots from earlier runs. Some scenes have no reference.",
                "trace": "Recorded actions from the paired panel checks.",
                "history": "Review your own saved comparisons.",
            }[mode]
        )
        timeline = mode in ("history", "trace")
        if hasattr(self, "step_clock"):
            self.step_clock.stop()
        self.play.setChecked(False)
        self.play.setText("Play")
        self.transport.setVisible(timeline)
        self.reset.setVisible(mode == "panel")
        self.list_title.setText("Reference scene" if mode in ("live", "android") else "Scenes")
        self.zoomed = None
        if timeline:
            self.load_history()
        else:
            self.rows = list(src.ARCHIVE if mode == "archive" else src.SCENES)
            if mode in ("android", "live"):
                self.rows = (["Auto match"] if mode == "live" else []) + [
                    "No reference",
                    "Title",
                    "Characters",
                    "Stage",
                ]
            self.scenes.addItems([LABELS.get(x, x) for x in self.rows])
            if mode == "panel":
                if not self.offline and not self.attach:
                    self.launch("start", lambda: ensure_panel())
                self.status.setText("Waiting for the panel preview…")
            elif mode == "archive":
                self.choose(0)
            else:
                self.choose(0)
                if not self.offline and not self.attach:
                    self.launch_runtime(mode)
        self.set_view(1 if mode == "android" else 0)

    def pin_frame(self):
        self.baseline = (self.scene, self.images[1], self.images[3]) if self.pin.isChecked() else None
        self.pin.setText("Clear baseline" if self.baseline else "Pin current OpenDS")
        self.set_view(0)

    def comparison(self):
        if not self.baseline:
            return self.images
        return [self.baseline[1], self.images[1], self.baseline[2], self.images[3]]

    def notify(self, text):
        self.notice.setVisible(bool(text))
        self.notice.setText(text[:240])

    def change_display(self):
        op = "detach" if self.images[3] else "attach"

        def request():
            for attempt in range(2):
                p = subprocess.run(
                    ["bash", src.STUDIO / "android/run.sh", op], timeout=45, capture_output=True, text=True
                )
                if not p.returncode:
                    return ""
                if attempt == 0:
                    time.sleep(1)
            raise RuntimeError((p.stderr or p.stdout)[-160:])

        self.ready = False
        self.notify("Changing lower display…")
        self.launch("display", request, self.notify, True)

    def live_scenario(self, preview=None):
        scenario = preview or self.scenario.currentData()
        if "scenario" in self.pending:
            return

        def request():
            p = subprocess.run(
                ["bash", src.STUDIO / "bridge/scenario.sh", scenario],
                timeout=6,
                capture_output=True,
                text=True,
            )
            return p.returncode, (p.stdout or p.stderr).strip()

        def finish(result):
            status, message = result
            if preview:
                if status:
                    self.title_preview.setCurrentIndex(self.previous_preview)
                else:
                    self.previous_preview = self.title_preview.findData(preview)
            self.notify(message)

        self.notify("Waiting for the game…")
        self.launch("scenario", request, finish, True)

    def launch_runtime(self, mode):
        if mode == "live" and live_running():
            self.status.setText("Connected to the current Unity session")
            return
        path = src.STUDIO / ("bridge/live.sh" if mode == "live" else "android/run.sh")
        src.OUT.mkdir(mode=0o700, parents=True, exist_ok=True)
        log = src.OUT / (mode + ".log")
        if not path.exists():
            self.status.setText("Launch script unavailable")
            return
        env = os.environ.copy()
        if mode == "live":
            profile = self.profile.currentData()
            if not profile:
                profile = time.strftime("studio-%Y%m%d-%H%M%S")
                self.profile.insertItem(self.profile.count() - 1, profile, profile)
                self.profile.setCurrentIndex(self.profile.findData(profile))
            env["OPENDS_PROFILE"] = profile
        with log.open("ab") as f:
            self.child = subprocess.Popen(
                ["bash", str(path)], cwd=src.STUDIO.parents[1], stdout=f, stderr=f, env=env
            )
        self.status.setText(f"Starting {MODES[mode]}…")

    def load_history(self):
        if self.mode == "trace":
            directories = sorted((src.CACHE / "opends-panel/flows").glob("*/review.html"), reverse=True)
            folder = self.folder or (
                max(directories[:6], key=lambda p: p.stat().st_size).parent if directories else None
            )
            self.folder = None
            self.rows = list(src.traces(folder)) if folder else []
            self.scenes.addItems(
                [f"{name.capitalize()}  ·  {step['action'].lstrip('#')}" for name, step, _ in self.rows]
            )
            self.list_title.setText("Recorded steps")
        else:
            self.rows = (
                [self.folder]
                if self.folder
                else [p.parent for p in sorted((src.OUT / "captures").glob("*/capture.json"), reverse=True)]
            )
            self.folder = None
            self.scenes.addItems(
                [
                    f"{p.name[4:6]}/{p.name[6:8]}   {p.name[9:11]}:{p.name[11:13]}:{p.name[13:15]}"
                    for p in self.rows
                ]
            )
            self.list_title.setText("Capture time")
        self.slider.blockSignals(True)
        self.slider.setRange(0, max(0, len(self.rows) - 1))
        self.slider.blockSignals(False)
        self.transport.setEnabled(bool(self.rows))
        if self.rows:
            self.choose(0)
        else:
            self.status.setText("No recordings yet. Run panel checks or capture a scene to get started.")

    def choose(self, index):
        if index < 0 or index >= len(self.rows):
            return
        self.scenes.setCurrentRow(index)
        if self.mode == "panel":
            self.scene = self.rows[index]
            self.reset_scene()
        elif self.mode == "archive":
            self.scene = self.rows[index]
            self.images = src.archive(self.scene)
        elif self.mode in ("live", "android"):
            self.scene = self.rows[index]
            if self.scene == "Auto match":
                self.scene = src.scene_of(self.data) if self.data else "Live Unity"
            if self.mode == "android" and self.scene != "No reference" and self.view == 1:
                self.set_view(0)
            a, _, b, _ = src.archive(self.scene)
            self.images[0] = a
            self.images[2] = b
        else:
            if self.mode == "trace":
                name, entry, path = self.rows[index]
                self.scene = src.scene_of(entry["after"])
                self.data = entry
                self.images = src.archive(self.scene)
                self.images[2:] = src.split(src.picture(path))
                self.status.setText(
                    entry["error"] or f"{name.capitalize()}   ·   {entry['action'].lstrip('#')}"
                )
            else:
                self.scene, self.images, self.data = src.load(self.rows[index])
                self.status.setText(f"Captured in {MODES.get(self.data['source'], self.data['source'])}")
            self.slider.blockSignals(True)
            self.slider.setValue(index)
            self.slider.blockSignals(False)
            self.position.setText(f"{index + 1} / {len(self.rows)}")
            self.step_back.setEnabled(index > 0)
            self.step_fwd.setEnabled(index < len(self.rows) - 1)
        self.render()

    def step(self, n):
        i = self.scenes.currentRow() + n
        if i >= len(self.rows):
            self.play.setChecked(False)
            self.play_pause()
        elif i >= 0:
            self.choose(i)

    def play_pause(self):
        if self.play.isChecked():
            if self.scenes.currentRow() == len(self.rows) - 1:
                self.choose(0)
            self.step_clock.start()
            self.play.setText("Pause")
        else:
            self.step_clock.stop()
            self.play.setText("Play")

    def set_view(self, index):
        self.view = index
        self.zoomed = None
        for i, tab in enumerate(self.tabs):
            tab.setChecked(i == index)
        self.render()

    def zoom(self, index):
        self.zoomed = None if self.zoomed == index else index
        self.render()

    def render(self):
        self.title.setText(
            LABELS.get(self.scene, self.scene) if self.scene != "No reference" else MODES[self.mode]
        )
        self.snap.setEnabled(any(self.images))
        self.pin.setEnabled(bool(self.baseline or self.images[1] or self.images[3]))
        pinned = self.baseline[0] if self.baseline else self.data.get("state", {}).get("baseline")
        self.names[0].setText("Before   ·   " + pinned if pinned else "OpenBonkDS")
        images = self.comparison()
        self.names[1].setText("Difference   ×3" if self.view == 2 else "OpenDS")
        for c in range(2):
            active = self.zoomed % 2 == c if self.zoomed is not None else c == 1 or self.view == 0
            self.names[c].setVisible(active)
            self.grid.setColumnStretch(c, int(active))
            self.grid.setRowStretch(
                1 + c, (45 if c == 0 else 55) if self.zoomed is None or self.zoomed // 2 == c else 0
            )
        for i, tile in enumerate(self.tiles):
            visible = self.zoomed == i if self.zoomed is not None else i % 2 == 1 or self.view == 0
            tile.setVisible(visible)
            if not visible:
                continue
            self.enlarge[i].setText("Restore" if self.zoomed == i else "Enlarge")
            image = images[i]
            source = "Recorded"
            if self.mode == "panel" and i >= 2:
                source = "Sample data"
            if self.mode in ("live", "android") and i % 2:
                source = "Unity" if i == 1 and self.mode == "live" else "Android"
            if self.mode == "trace" and i >= 2:
                source = "Replay"
            if self.mode == "history":
                source = "Saved"
            if self.baseline and i % 2 == 0:
                source = "Pinned"
            empty = "No matching capture"
            if self.view == 2:
                source = "Absolute RGB difference"
                image = src.difference(images[i - 1], image)
                empty = "Requires both images at the same size"
            if not image:
                source = "Unavailable"
            self.captions[i].setText(
                ("Upper" if i < 2 else "Lower")
                + "   ·   "
                + source
                + (f"   ·   {image.width} × {image.height}" if image else "")
            )
            if i == 3:
                details = self.data.get("after", self.data.get("state", self.data))
                self.screens[i].bounds = (
                    details.get("buttons", []) if self.inspect.isChecked() and self.view != 2 else []
                )
            self.screens[i].update_image(image, empty)
        if self.inspect.isChecked():
            text = json.dumps(self.data, ensure_ascii=False, indent=2)
            if self.detail.toPlainText() != text:
                self.detail.setPlainText(text)

    def inspect_toggle(self):
        self.detail.setVisible(self.inspect.isChecked())
        self.render()

    def tick(self):
        if (
            self.stopping
            or self.mode not in ("panel", "live", "android")
            or self.offline
            or self.isMinimized()
        ):
            return
        if "checks" in self.pending or "scene" in self.pending or "display" in self.pending:
            return
        if not self.isActiveWindow() and time.monotonic() - self.last_capture < 0.5:
            return
        self.last_capture = time.monotonic()
        if self.child and self.child.poll() not in (None, 0):
            self.status.setText(f"Launch failed. See {src.OUT / (self.mode + '.log')}")
            return
        if self.mode == "live":
            if not (src.OUT / "linux-window.json").is_file():
                self.status.setText("Waiting for the Unity player…")
                return
            self.launch("upper", src.linux_frame, self.update_upper)
            self.launch("lower", lambda: src.screencap("live"), self.update_lower)
            if time.monotonic() - self.last_state > 0.65:
                self.last_state = time.monotonic()
                self.launch("metadata", src.state, self.update_metadata)
        elif self.mode == "android":
            self.launch("frame", lambda: src.capture("android"), self.update_frame)
        elif not live_running():
            self.launch("frame", lambda: src.capture("panel"), self.update_frame)
        else:
            self.status.setText("Live Unity is using the panel. Select Live Unity to connect.")

    def update_metadata(self, metadata):
        self.data = metadata
        title = metadata.get("live") and metadata.get("scene") == "Megabonk"
        self.title_preview_label.setVisible(bool(title))
        self.title_preview.setVisible(bool(title))
        self.scenario.setVisible(not title)
        self.trigger.setVisible(not title)
        finding = title_inspector.diagnose(self.images[1], metadata)
        if finding:
            self.data["titleCheck"] = finding
        if self.scenes.currentRow() == 0 and self.scene != src.scene_of(metadata):
            self.choose(0)

    def update_upper(self, image):
        self.images[1] = image
        if self.view == 2:
            self.render()
        else:
            self.screens[1].update_image(image, "")
            self.captions[1].setText(f"Upper   ·   Unity   ·   {image.width} × {image.height}")
            self.snap.setEnabled(True)

    def update_lower(self, image):
        if image.width > 2 * image.height:
            self.status.setText("Waiting for the live panel…")
            return
        self.ready = True
        self.images[3] = image
        finding = self.data.get("titleCheck", {})
        if finding.get("overlap", 0) >= 0.55:
            self.status.setText("Play is visible on both screens. Inspect state to review the handoff.")
        else:
            self.status.setText(
                "Click either OpenDS screen. WASD moves the player. Arrows and Enter control the lower panel."
            )
        self.render()

    def update_frame(self, result):
        scene, images, state = result
        self.ready = True
        if self.mode == "panel":
            if self.last_pid and state["pid"] != self.last_pid and self.scene in src.SCENES:
                self.last_pid = state["pid"]
                self.reset_scene()
                return
            self.last_pid = state["pid"]
            self.scene = scene
            self.scenes.setCurrentRow(self.rows.index(scene) if scene in self.rows else -1)
            self.images = images
            self.data = state
            self.status.setText(
                "Use the OpenDS lower screen to control both panels. Right-click a screen to enlarge."
                if images[2]
                else "The reference panel is unavailable. Click the OpenDS lower screen to interact."
            )
        else:
            self.images[1], self.images[3] = images[1], images[3]
            self.toggle_display.setText("Disconnect lower screen" if images[3] else "Connect lower screen")
            self.status.setText("Click either OpenDS screen. Select a reference scene to compare.")
        self.render()

    def reset_scene(self):
        if self.mode == "panel" and self.scene in src.SCENES and not live_running():
            scene = self.scene
            self.launch("scene", lambda: src.preset(scene), inputs=True)

    def snapshot(self):
        self.notify("Saving screens…")
        state = self.data.copy()
        if self.baseline:
            state["baseline"] = self.baseline[0]
        args = (self.scene, self.comparison().copy(), state, self.mode)
        self.launch("save", lambda: src.save(*args), lambda path: self.notify(f"Saved {path.name}"))

    def open_folder(self):
        folder = src.OUT / "captures"
        folder.mkdir(parents=True, mode=0o700, exist_ok=True)
        QDesktopServices.openUrl(QUrl.fromLocalFile(str(folder)))

    def run_tests(self):
        if live_running():
            self.status.setText("Panel checks need the standalone preview.")
            return
        self.status.setText("Checking panel flows. Controls are paused until the replay finishes…")
        self.scenes.setEnabled(False)
        self.check.setEnabled(False)
        self.mode_list.setEnabled(False)

        def check():
            p = subprocess.run(
                [sys.executable, src.STUDIO.parent / "preview/flow.py", "--images"],
                capture_output=True,
                text=True,
            )
            return p

        def finished(p):
            self.scenes.setEnabled(True)
            self.check.setEnabled(True)
            self.mode_list.setEnabled(True)
            reports = [Path(line) for line in p.stdout.splitlines() if line.endswith("/review.html")]
            if reports:
                self.folder = reports[-1].parent
                self.mode_list.setCurrentIndex(list(MODES).index("trace"))
                errors = [i for i, (_, step, _) in enumerate(self.rows) if step["error"]]
                if errors:
                    self.choose(errors[0])
            if p.returncode:
                self.status.setText(p.stderr[-220:])

        self.launch("checks", check, finished)

    def gesture(self, index, action):
        if not self.accepts_input() or index % 2 == 0:
            return
        if isinstance(action, str):
            self.send(action)
            return
        mode = self.mode
        x, y, r, b, duration = action
        if index == 1 and mode == "panel":
            return
        if mode == "live" and index == 1:
            self.launch(
                None, lambda: src.xinput("mousemove", "--window", "%id", x, y, "click", "1"), inputs=True
            )
            return
        if mode == "panel" and self.images[2]:
            x += self.images[2].width
            r += self.images[2].width

        def touch():
            display = []
            if mode == "android":
                screen = "0" if index == 1 else (src.BUILD / "studio-android/display-id").read_text().strip()
                if not screen.isdigit():
                    raise RuntimeError("Waiting for the Android display ID")
                display = ["-d", screen]
            command = (
                ["tap", x, y]
                if abs(x - r) + abs(y - b) < 7 and duration < 380
                else ["swipe", x, y, r, b, min(duration, 2000)]
            )
            src.adb(mode, "shell", "input", *display, *command)

        self.launch(None, touch, inputs=True)

    def accepts_input(self):
        return (
            self.ready
            and self.mode in ("panel", "live", "android")
            and self.view != 2
            and not self.offline
            and "checks" not in self.pending
            and not (self.mode == "panel" and live_running())
        )

    def send(self, key):
        if self.accepts_input():
            mode = self.mode
            self.launch(
                None, lambda: src.adb(mode, "shell", "input", "keyevent", "KEYCODE_" + key), inputs=True
            )

    def gamepad(self):
        for key in self.pad.poll():
            if self.isActiveWindow():
                self.send(key)

    def release_keys(self):
        if self.held:
            keys = list(self.held)
            self.held.clear()
            self.inputs.submit(src.xinput, "keyup", *keys)

    def eventFilter(self, obj, event):
        if event.type() == QEvent.WindowDeactivate and obj == self:
            self.release_keys()
        if (
            event.type() not in (QEvent.KeyPress, QEvent.KeyRelease)
            or not self.isActiveWindow()
            or event.modifiers() & (Qt.ControlModifier | Qt.AltModifier | Qt.MetaModifier)
            or any(
                c.view().isVisible()
                for c in [self.mode_list, self.scenario, self.title_preview, self.profile]
            )
        ):
            return False
        key = event.key()
        press = event.type() == QEvent.KeyPress
        if key == Qt.Key_Escape and self.zoomed is not None:
            if press:
                self.zoom(None)
            return True
        if self.mode in ("history", "trace") and key in (Qt.Key_Left, Qt.Key_Right, Qt.Key_Space):
            if press:
                if key == Qt.Key_Space:
                    self.play.click()
                else:
                    self.step(-1 if key == Qt.Key_Left else 1)
            return True
        if not self.accepts_input():
            return False
        if self.mode == "live" and key in (
            Qt.Key_W,
            Qt.Key_A,
            Qt.Key_S,
            Qt.Key_D,
            Qt.Key_Space,
            Qt.Key_Escape,
        ):
            symbol = {Qt.Key_Space: "space", Qt.Key_Escape: "Escape"}.get(key, chr(key).lower())
            if not event.isAutoRepeat():
                if press:
                    self.held.add(symbol)
                else:
                    self.held.discard(symbol)
                self.launch(None, lambda: src.xinput("keydown" if press else "keyup", symbol), inputs=True)
            return True
        android = next((v for n, v in ARROWS.items() if key == getattr(Qt, "Key_" + n)), None)
        if self.mode == "panel" and 48 <= key <= 90 and chr(key) in "NCRPMBGUVSDTHLOXF0EJ":
            android = chr(key)
        if android:
            if press and not event.isAutoRepeat():
                self.send(android)
            return True
        return False

    def closeEvent(self, event):
        self.release_keys()
        self.session += 1
        if self.child and self.child.poll() is None and self.mode == "live":
            self.stopping = True
            self.child.terminate()
            try:
                self.child.wait(timeout=4)
            except subprocess.TimeoutExpired:
                # Leave its signal handler alive to retire the private server.
                pass
        self.clock.stop()
        self.keys.stop()
        self.jobs.shutdown(wait=False)
        self.inputs.shutdown(wait=False)
        event.accept()


def ensure_panel():
    if not live_running():
        subprocess.run(
            ["systemctl", "--user", "start", "opends-panel-preview.service"], check=True, timeout=10
        )


def live_running():
    try:
        pid = int((src.CACHE / "opends-panel/live.pid").read_text())
        return b"/live.sh" in Path(f"/proc/{pid}/cmdline").read_bytes()
    except (OSError, ValueError):
        return False


def main(mode="panel", folder=None, offline=False, attach=False):
    app = QApplication([sys.argv[0]])
    app.setApplicationName("OpenDS Studio")
    app.setDesktopFileName("opends-studio")
    app.setStyle("Fusion")
    app.setStyleSheet((HERE / "theme.qss").read_text())
    window = Studio(mode, folder, offline, attach)
    window.show()
    return app.exec()
