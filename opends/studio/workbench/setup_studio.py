# SPDX-License-Identifier: GPL-3.0-or-later
from pathlib import Path
import os
import subprocess

from sources import HOME, STUDIO


def install():
    launcher = STUDIO / "opends-studio"
    link = HOME / ".local/bin/opends-studio"
    desktop = (
        Path(os.environ.get("XDG_DATA_HOME", HOME / ".local/share")) / "applications/opends-studio.desktop"
    )
    link.parent.mkdir(parents=True, exist_ok=True)
    desktop.parent.mkdir(parents=True, exist_ok=True)
    if not link.exists() and not link.is_symlink():
        link.symlink_to(launcher)
    elif link.resolve() != launcher:
        raise RuntimeError(f"Existing launcher at {link} points elsewhere")
    desktop.write_text(f"""[Desktop Entry]
Type=Application
Name=OpenDS Studio
Comment=Compare both screens and replay OpenDS sessions
Exec="{launcher}"
Icon={STUDIO}/workbench/studio.svg
Terminal=false
Categories=Development;
StartupWMClass=opends-studio
""")
    desktop.chmod(0o644)
    service = (
        Path(os.environ.get("XDG_CONFIG_HOME", HOME / ".config"))
        / "systemd/user/opends-panel-preview.service"
    )
    if not service.exists():
        from sources import BUILD

        private = Path(os.environ.get("XDG_DATA_HOME", HOME / ".local/share")) / "opends-panel"
        opts = []
        for flag, path in (
            ("--reference", private / "source/Bonk-Duo.apk"),
            ("--capture", private / "forest"),
            ("--textures", BUILD / "game-output/steam/build/workspace/Assets/Texture2D"),
        ):
            if path.exists():
                opts.append(f'{flag} "{path}"')
        service.parent.mkdir(parents=True, exist_ok=True)
        service.write_text(f'''[Unit]
Description=OpenDS lower display preview

[Service]
WorkingDirectory={STUDIO.parents[1]}
ExecStart=/usr/bin/python3 -u "{STUDIO.parent}/preview/panel.py" --watch {" ".join(opts)}
''')
        subprocess.run(["systemctl", "--user", "daemon-reload"], check=True)
    print(link)
    print(desktop)
