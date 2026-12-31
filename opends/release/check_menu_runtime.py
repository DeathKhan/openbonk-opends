#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Verify that the preserved Unity player can serve the current lower-screen menus."""
from pathlib import Path
import sys


def check(metadata):
    required = (b"CanShowInMenu", b"MenuTitle", b"MenuSubtitle", b"IsUndiscoveredInMenus", b"MaskedIcon", b"Silhouette", b"ShopRows", b"OpenShop",
                b"get_ActiveUnlocks", b"OpenUnlocks", b"SetPickerOwnsFocus", b"DashboardClaim",
                b"OpenDsShrineArt", b"ShrineInfo")
    missing = [name.decode() for name in required if name + b"\0" not in metadata]
    if missing:
        raise ValueError("Rebuild the Unity player from this checkout for the current menu and controller support. "
                         "Missing runtime symbols: " + ", ".join(missing))


if __name__ == "__main__":
    try:
        check(Path(sys.argv[1]).read_bytes())
    except (OSError, ValueError) as exc:
        sys.exit(str(exc))
