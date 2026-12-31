#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Use the installed game's complete motion clips and texture mipmaps in a local Android export."""
import argparse
from collections import defaultdict
from copy import copy
import hashlib
import importlib.util
import json
from pathlib import Path
import re
import shutil
import tempfile
import zipfile

TOOLS = Path(__file__).resolve().parent


def module(name):
    spec = importlib.util.spec_from_file_location(name, TOOLS / (name + '.py'))
    result = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(result)
    return result


objects = module('experimental-exact-object-plan')
textures = module('experimental-partial-rgba-plan')
bindings = module('animation_binding_reorder')
texture_plan = module('experimental-converted-texture-plan')
SOURCE_GROUPS = ('sharedassets0', 'sharedassets1', 'sharedassets2', 'sharedassets4', 'resources')


def sha(data):
    return hashlib.sha256(data).hexdigest()


def has_object_reference(value):
    if isinstance(value, dict):
        if 'm_FileID' in value and 'm_PathID' in value:
            return bool(value['m_FileID'] or value['m_PathID'])
        return any(has_object_reference(child) for child in value.values())
    if isinstance(value, list) and value and isinstance(value[0], (dict, list)):
        return any(has_object_reference(child) for child in value)
    return False


def clip_layout_matches(target, source):
    """Retain Android-specific clip settings, events and object references."""
    if has_object_reference(source) or has_object_reference(target):
        return False
    try:
        left = target['m_MuscleClip']['m_Clip']['data']['m_StreamedClip']
        right = source['m_MuscleClip']['m_Clip']['data']['m_StreamedClip']
        target_samples, source_samples = left['data'], right['data']
        count = left['curveCount']
    except (KeyError, TypeError):
        return False
    if type(count) is not int or not 0 <= count <= 65536 or len(target_samples) != len(source_samples):
        return False
    left['data'], right['data'] = [], []
    try:
        if target == source:
            mapping = range(count)
        else:
            # Bindings and value deltas may be reordered together during export.
            mapping = bindings.binding_map(target, source)
        bindings.coefficient_pairs(target_samples, source_samples, mapping)
        return True
    except (KeyError, TypeError, ValueError):
        return False
    finally:
        left['data'], right['data'] = target_samples, source_samples


def source_indexes(folder):
    import UnityPy

    clips, images = defaultdict(list), defaultdict(list)
    for group in SOURCE_GROUPS:
        file = folder / (group + '.assets')
        if not file.is_file():
            continue
        for obj in UnityPy.load(str(file)).objects:
            if obj.type.name == 'AnimationClip' and group in ('sharedassets1', 'sharedassets2'):
                clips[(obj.peek_name(), obj.byte_size)].append(obj)
            elif obj.type.name == 'Texture2D':
                tex = obj.read()
                images[(tex.m_Name, tex.m_Width, tex.m_Height)].append((group, obj, tex))
    return clips, images


def clip_bytes(obj, candidates):
    if not candidates:
        return None
    original = obj.get_raw_data()
    target = obj.read_typetree()
    matches = {}
    for src in candidates:
        if obj.serialized_type.old_type_hash != src.serialized_type.old_type_hash:
            continue
        raw = src.get_raw_data()
        if raw == original:
            return None
        if clip_layout_matches(target, src.read_typetree()):
            matches[sha(raw)] = raw
    return next(iter(matches.values())) if len(matches) == 1 else None


def image_error(a, b, alpha):
    from PIL import Image, ImageChops, ImageStat

    if not alpha:
        return sum(ImageStat.Stat(ImageChops.difference(a.convert('RGB'), b.convert('RGB'))).mean) / 3
    background = Image.new('RGBA', a.size, (0, 0, 0, 255))
    ac = Image.alpha_composite(background, a).convert('RGB')
    bc = Image.alpha_composite(background, b).convert('RGB')
    colors = sum(ImageStat.Stat(ImageChops.difference(ac, bc)).mean) / 3
    opacity = ImageStat.Stat(ImageChops.difference(a.getchannel('A'), b.getchannel('A'))).mean[0]
    return max(colors, opacity)


def top_image(texture, payload):
    from UnityPy.export import Texture2DConverter

    w, h, fmt = texture.m_Width, texture.m_Height, int(texture.m_TextureFormat)
    size = textures.study.mip_size(fmt, w, h)
    return Texture2DConverter.parse_image_data(payload[:size], w, h, fmt, texture.object_reader.version,
                                                texture.object_reader.platform).convert('RGBA')


def select_texture(target, original, index):
    name, w, h = target.m_Name, target.m_Width, target.m_Height
    fmt = int(target.m_TextureFormat)
    # Unity adds ordinal suffixes or the exporter's collision suffix when asset names repeat.
    names = dict.fromkeys((name, re.sub(r'__openbonk_[0-9a-f]+$', '', name), re.sub(r'_[0-9]+$', '', name)))
    reference = top_image(target, original)
    matches = {}
    for alias in names:
        for group, obj, texture in index.get((alias, w, h), []):
            if (texture.m_TextureDimension, texture.m_ImageCount, texture.m_ColorSpace, texture.m_MipCount) != (
                    target.m_TextureDimension, 1, target.m_ColorSpace, target.m_MipCount):
                continue
            source_format = int(texture.m_TextureFormat)
            if source_format not in (1, 3, 4, 10, 12, 25):
                continue
            raw = bytes(texture.get_image_data())
            digest = sha(raw)
            image = top_image(texture, raw)
            # DXT5 normal maps may store the X and Y components in alpha and green.
            for normal in ((False, True) if source_format == 12 and fmt == 4 else (False,)):
                key = digest, source_format, normal
                if key not in matches:
                    pixels = textures.study.normal_image(image) if normal else image
                    score = image_error(reference, pixels, fmt != 45)
                    matches[key] = score, group, obj, texture, normal
    # Absolute error is in 8-bit channel units on the decoded top mip.
    # A distinct runner-up must have a measurable separation, even on near-black maps.
    ranked = sorted(matches.values(), key=lambda row: row[0])
    if not ranked or ranked[0][0] > 14:
        return None
    if len(ranked) > 1 and ranked[1][0] - ranked[0][0] < max(1, ranked[0][0] / 4):
        return None
    return ranked[0][1:]


def source_location(folder, group, obj, texture, payload):
    stream = texture.m_StreamData
    if stream and stream.path:
        name, offset = stream.path, stream.offset
        if name != group + '.assets.resS' or stream.size != len(payload):
            raise ValueError('Unexpected Steam texture stream')
    else:
        body = obj.get_raw_data()
        if body.count(payload) != 1:
            raise ValueError('Ambiguous inline Steam texture')
        name, offset = group + '.assets', obj.byte_start + body.index(payload)
    with (folder / name).open('rb') as file:
        file.seek(offset)
        if file.read(len(payload)) != payload:
            raise ValueError('Steam texture offset differs')
    return name, offset


def texture_record(folder, obj, parts, index, encoder):
    target = obj.read()
    original = bytes(target.image_data)
    fmt = int(target.m_TextureFormat)
    if (not original or not any(original) or target.m_ImageCount != 1 or target.m_TextureDimension != 2
            or fmt not in (4, 45, 47) or max(target.m_Width, target.m_Height) > 2048):
        return None
    selected = select_texture(target, original, index)
    if selected is None:
        return None
    group, src_obj, src, normal = selected
    payload = bytes(src.get_image_data())
    name, offset = source_location(folder, group, src_obj, src, payload)
    quality = fmt in (45, 47)
    encoded = textures.converted(src, target.m_Width, target.m_Height, target.m_MipCount, fmt,
                                 encoder if quality else None)
    if normal:
        encoded = textures.normal_rgba.reconstruct(encoded)
    if len(encoded) != len(original):
        raise ValueError('Texture conversion changed the mip chain size')
    body = obj.get_raw_data()
    if body.count(original) != 1:
        raise ValueError('Ambiguous Android texture payload')
    start = obj.byte_start + body.index(original)
    row = dict(source=name, source_offset=offset, source_size=len(payload), source_sha256=sha(payload),
               width=target.m_Width, height=target.m_Height, mips=target.m_MipCount,
               source_format=int(src.m_TextureFormat), target_format=fmt, normal=False, quality=quality,
               direct_normal=False, target_size=len(encoded), target_sha256=sha(encoded),
               fragments=texture_plan.fragments(parts, start, len(encoded)))
    if normal:
        row['normal_rgba'] = True
        texture_plan.normal_rgba_mode(row)
    return start, encoded, row


def stage(folder, archive, manifest, library, output):
    import UnityPy

    if output.exists() or not output.parent.is_dir():
        raise ValueError('Choose a new output directory')
    folder, archive, manifest, library = (p.resolve(strict=True) for p in (folder, archive, manifest, library))
    if output.resolve().is_relative_to(folder):
        raise ValueError('Keep build output outside the game installation')
    clips, images = source_indexes(folder)
    existing = json.loads(manifest.read_bytes())['textures']
    handled = {(row['group'], row['target_id']) for row in existing}
    encoder = textures.study.load_quality_encoder(library)
    prepared = []
    clip_count = 0
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        temp = Path(tmp)
        with zipfile.ZipFile(archive) as zin, zipfile.ZipFile(temp / 'converted.obb', 'x') as zout:
            infos = zin.infolist()
            if len(infos) != len({i.filename for i in infos}):
                raise ValueError('Duplicate Unity archive entry')
            patches = {}
            for group, parts in objects.asset_groups(zin).items():
                if not (re.fullmatch(r'sharedassets[0124]\.assets', group) or re.fullmatch(r'[0-9a-f]{32}', group)):
                    continue
                data = b''.join(zin.read(i) for i in parts)
                changed = bytearray(data)
                modified = False
                for obj in UnityPy.load(data).objects:
                    if obj.type.name == 'AnimationClip':
                        raw = clip_bytes(obj, clips.get((obj.peek_name(), obj.byte_size), []))
                        if raw is None:
                            continue
                        start, payload = obj.byte_start, raw
                        clip_count += 1
                    elif obj.type.name == 'Texture2D' and (group.removesuffix('.assets'), obj.path_id) not in handled:
                        result = texture_record(folder, obj, parts, images, encoder)
                        if result is None:
                            continue
                        start, payload, row = result
                        prepared.append(row)
                    else:
                        continue
                    if start < obj.byte_start or start + len(payload) > obj.byte_start + obj.byte_size:
                        raise ValueError('Asset exceeds the serialized object')
                    changed[start:start + len(payload)] = payload
                    modified = True
                if modified:
                    base = 0
                    for part in parts:
                        end = base + part.file_size
                        if changed[base:end] != data[base:end]:
                            patches[part.filename] = changed[base:end]
                        base = end
            for part in infos:
                if part.filename in patches:
                    zout.writestr(copy(part), patches[part.filename])
                else:
                    with zin.open(part) as source, zout.open(copy(part), 'w') as dest:
                        shutil.copyfileobj(source, dest, 1024 * 1024)
        (temp / 'textures.json').write_text(json.dumps({'schema': 1, 'records': prepared}, separators=(',', ':')))
        temp.rename(output)
    print(f'Imported {clip_count} complete Steam clips and {len(prepared)} complete Steam texture mip chains.')


def whole_texture_span(remaining, converted):
    """Earlier plans may already own an entire split. Never encode per-pixel masks."""
    if len(remaining) != len(converted):
        raise ValueError('Steam and Android texture spans differ in size')
    if remaining == converted:
        return True
    if any(remaining):
        raise ValueError('Texture only partly matches its Steam conversion')
    return False


def build_plan(folder, archive, manifest, library, output):
    """The Android texture reader fills these bytes from the selected Steam folder."""
    if output.exists() or not output.parent.is_dir() or output.resolve().is_relative_to(folder.resolve()):
        raise ValueError('Choose a new build directory outside the game')
    spec = json.loads(manifest.read_bytes())
    if spec.get('schema') != 1 or not 0 < len(spec['records']) <= 5000:
        raise ValueError('Invalid converted texture list')
    encoder = textures.study.load_quality_encoder(library)
    rows, sources, patches = [], {}, {}
    touched = defaultdict(list)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        temp = Path(tmp)
        with zipfile.ZipFile(archive) as zin:
            infos = zin.infolist()
            if len(infos) != len({i.filename for i in infos}):
                raise ValueError('Duplicate template entry')
            for row in spec['records']:
                name, offset, length = row['source'], row['source_offset'], row['source_size']
                if (not re.fullmatch(r'(?:sharedassets[0124]|resources)\.assets(?:\.resS)?', name)
                        or type(offset) is not int or offset < 0 or type(length) is not int or not 0 < length <= 64 * 1024 * 1024):
                    raise ValueError('Invalid installed texture source')
                path = folder / name
                if name not in sources:
                    sources[name] = objects.file_hash(path)
                with path.open('rb') as steam:
                    steam.seek(offset)
                    payload = steam.read(length)
                if len(payload) != length or sha(payload) != row['source_sha256']:
                    raise ValueError('Installed texture data differs')
                pixels = texture_plan.convert_texture(payload, row, encoder)
                fragments = []
                pos = 0
                for fragment in row['fragments']:
                    entry = fragment['entry']
                    start, size = fragment['target_offset'], fragment['size']
                    if (not textures.ENTRY.fullmatch(entry) or fragment['converted_offset'] != pos
                            or start < 0 or size <= 0 or pos + size > len(pixels)):
                        raise ValueError('Invalid texture split')
                    if entry not in patches:
                        patches[entry] = bytearray(zin.read(entry))
                    part = patches[entry]
                    end = start + size
                    if end > len(part) or any(start < hi and lo < end for lo, hi in touched[entry]):
                        raise ValueError('Overlapping or incomplete texture split')
                    touched[entry].append((start, end))
                    existing = part[start:end]
                    if whole_texture_span(existing, pixels[pos:pos + size]):
                        blank = bytes(size)
                        fragments.append(dict(fragment, whole=True,
                                              original_sha256=sha(existing), masked_sha256=sha(blank)))
                        part[start:end] = blank
                    pos += size
                if pos != len(pixels):
                    raise ValueError('Texture mip chain was not completely covered')
                if fragments:
                    rows.append(dict(row, id=len(rows), fragments=fragments))
            if not rows:
                raise ValueError('No installed texture data was selected')
            with zipfile.ZipFile(temp / 'template.obb', 'x') as dest:
                for entry in infos:
                    if entry.filename in patches:
                        dest.writestr(copy(entry), patches.pop(entry.filename))
                    else:
                        with zin.open(entry) as source, dest.open(copy(entry), 'w') as sink:
                            shutil.copyfileobj(source, sink, 1024 * 1024)
        used = {row['source'] for row in rows}
        plan = dict(schema=1, kind='experimental-partial-rgba-texture-offsets',
                    template_sha256=objects.file_hash(temp / 'template.obb'),
                    sources={name: sources[name] for name in sorted(used)}, records=rows)
        (temp / 'android-plan.json').write_text(json.dumps(plan, separators=(',', ':')))
        temp.rename(output)
    print(f'Prepared {len(rows)} texture records from the installed game.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='command', required=True)
    for name in ('prepare', 'plan'):
        command = commands.add_parser(name)
        for option in ('steam-data', 'obb', 'manifest', 'quality-library', 'output'):
            command.add_argument('--' + option, type=Path, required=True)
    args = parser.parse_args()
    action = stage if args.command == 'prepare' else build_plan
    action(args.steam_data, args.obb, args.manifest, args.quality_library, args.output)
