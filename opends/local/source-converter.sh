#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Build the Android installer inputs from the player's own compatible Steam files.
set -euo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd)
exec "${OPENDS_PYTHON:-python3}" "$root/tools/build-steam-research-launcher.py" \
    --include-rewired --quality-textures --player-assets --font-fallback --resource-fallback --shadow-fallback \
    --partial-rgba --shared0-fonts --normal-fallback --animation-curve-fallback \
    --nodraw-fallback --atlas-fallback --lightmap-fallback --emission-fallback --fox-fallback --emoji-fallback \
    --localization-cab --localization-small --reordered-animation-bindings --neighboring-animation-keys "$@"
