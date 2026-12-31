#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Bind the personal installer to its verified converter and preserve existing installs."""
from argparse import ArgumentParser
from contextlib import redirect_stdout
from pathlib import Path
import re
import runpy
import sys
import tempfile
import zipfile

archive = runpy.run_path(str(Path(__file__).resolve().parents[2] / 'tools/rebind-audio-plan.py'))
PIN = re.compile(r'\b([A-Z_]*SHA256)\s*=\s*"([0-9a-fA-F]{64}|)"')


def player_contract(player, converter, obbs, player_assets=None):
    original = player.read_text(encoding='ascii')
    source = dict(PIN.findall(original))
    converted = dict(PIN.findall(converter.read_text(encoding='ascii')))
    old, new = source.get('SHA256'), converted.get('SHA256')
    if not old or not new:
        raise ValueError('Both the player and converter must specify an exact Android game-data hash.')
    if player_assets:
        if obbs:
            raise ValueError('Choose one game data verification mode.')
        previous, updated, steam, manifest, library = player_assets
        obbs = (previous, updated)
    if obbs:
        if [archive['hash_file'](path) for path in obbs] != [old, new]:
            raise ValueError('The supplied OBBs must match the player and converter respectively.')
        if player_assets:
            owned = runpy.run_path(str(Path(__file__).resolve().parents[2] / 'tools/player-owned-assets.py'))
            with tempfile.TemporaryDirectory(prefix='opends-verify-') as tmp:
                generated = Path(tmp) / 'player'
                with redirect_stdout(sys.stderr):
                    owned['stage'](steam, previous, manifest, library, generated)
                archive['check_entries'](generated / 'converted.obb', updated, normalize_localization=True, allow_unused_desktop=True)
            print('Verified player-sourced assets and all other game data.', file=sys.stderr)
        else:
            count = archive['check_entries'](*obbs, normalize_localization=True, allow_unused_desktop=True)
            print(f'Game data verified. {count} localization bundles have equivalent UnityFS storage.', file=sys.stderr)
    if old == new:
        return original
    if not obbs:
        raise ValueError('The expected game data changed. Supply both OBBs with --equivalent-data to verify it.')
    source['SHA256'] = new
    if old not in [v for k, v in source.items() if k != 'SHA256']:
        slot = next((k for k, v in source.items() if k != 'SHA256' and not v), None)
        if slot is None:
            raise ValueError('The player has no free legacy hash slot. Existing imports must stay compatible.')
        source[slot] = old
    return PIN.sub(lambda m: m.group(0).replace('"' + m[2] + '"', '"' + source[m[1]] + '"'), original)


if __name__ == '__main__':
    args = ArgumentParser(description=__doc__)
    args.add_argument('player', type=Path)
    args.add_argument('converter', type=Path)
    modes = args.add_mutually_exclusive_group()
    modes.add_argument('--player-assets', type=Path, nargs=5,
                       metavar=('PREVIOUS_OBB', 'CONVERTED_OBB', 'STEAM_DATA', 'TEXTURE_MANIFEST', 'ENCODER'))
    modes.add_argument('--equivalent-data', type=Path, nargs=2, metavar=('PREVIOUS_OBB', 'CONVERTED_OBB'))
    options = args.parse_args()
    try:
        sys.stdout.write(player_contract(options.player, options.converter, options.equivalent_data, options.player_assets))
    except (ValueError, OSError, zipfile.BadZipFile) as error:
        args.exit(1, str(error) + '\n')
