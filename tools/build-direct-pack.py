#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Build the clean, template-free assets/opends-direct/ pack for public OpenDS APKs.

Inputs (zero proprietary Megabonk assets):
  1. Clean GPLv3 + Unity package Android Vulkan shader bundle (opends-shaders.bundle)
  2. The Gradle project's own assets/bin/Data/globalgamemanagers and globalgamemanagers.assets.split*

Outputs into <gradle>/unityLibrary/src/main/assets/opends-direct/:
  - shaders.pack.gz       (gzipped ODSP table of clean Vulkan Shader heads + ComputeShaders)
  - android-ggm-parts.bin (ODGG table of PlayerSettings, InputManager, MonoManager, GraphicsSettings, BuildSettings)
  - android-scripts.txt   (assembly\tnamespace\tclass\tandroidPathId)
"""
import argparse
import gzip
import struct
from pathlib import Path
import UnityPy

GGM_KEEP_PIDS = (1, 2, 4, 6, 7, 11)


def shader_head(obj) -> tuple[str, bytes] | None:
    tt = obj.read_typetree(check_read=False)
    name = tt.get("m_ParsedForm", {}).get("m_Name", "")
    plats = tt.get("platforms", [])
    if not name or 18 not in plats:
        return None
    deps = tt.get("m_Dependencies", [])
    nmt = tt.get("m_NonModifiableTextures", [])
    if nmt:
        raise ValueError(f"Shader {name} has non-empty m_NonModifiableTextures")
    raw = obj.get_raw_data()
    # Tail layout: int32 depCount + depCount*12 + int32 nmtCount(0) + int32 shaderIsBaked
    tail_len = 4 + len(deps) * 12 + 4 + 4
    c_deps = struct.unpack_from("<i", raw, len(raw) - tail_len)[0]
    c_nmt = struct.unpack_from("<i", raw, len(raw) - 8)[0]
    if c_deps != len(deps) or c_nmt != 0:
        raise ValueError(f"Unexpected Shader tail for {name}: c_deps={c_deps} vs {len(deps)}, c_nmt={c_nmt}")
    return name, raw[:-tail_len]


def build_pack(shader_bundle: Path, data_dir: Path, out_dir: Path, strip_apk_files: bool) -> None:
    out_dir.mkdir(parents=True, exist_ok=True)

    # 1. shaders.pack.gz
    env = UnityPy.load(str(shader_bundle))
    entries = []
    seen = set()
    for obj in env.objects:
        if obj.type.name == "Shader":
            res = shader_head(obj)
            if res is not None and (0, res[0]) not in seen:
                seen.add((0, res[0]))
                entries.append((0, res[0], res[1]))
        elif obj.type.name == "ComputeShader":
            cname = obj.peek_name()
            if cname and (1, cname) not in seen:
                seen.add((1, cname))
                entries.append((1, cname, obj.get_raw_data()))

    buf = bytearray()
    buf += b"ODSP"
    buf += struct.pack("<I", len(entries))
    for kind, name, payload in sorted(entries, key=lambda e: (e[0], e[1])):
        nb = name.encode("utf-8")
        buf += struct.pack("<BH", kind, len(nb))
        buf += nb
        buf += struct.pack("<I", len(payload))
        buf += payload
    shaders_bin = out_dir / "shaders.pack"
    shaders_bin.write_bytes(buf)

    # 2. android-ggm-parts.bin
    ggm_path = data_dir / "globalgamemanagers"
    ggm_sf = UnityPy.load(str(ggm_path)).file
    gbuf = bytearray()
    gbuf += b"ODGG"
    gbuf += struct.pack("<I", len(GGM_KEEP_PIDS))
    for pid in GGM_KEEP_PIDS:
        raw = ggm_sf.objects[pid].get_raw_data()
        gbuf += struct.pack("<qI", pid, len(raw))
        gbuf += raw
    (out_dir / "android-ggm-parts.bin").write_bytes(gbuf)

    # 3. android-scripts.txt
    ggma_parts = sorted(
        data_dir.glob("globalgamemanagers.assets.split*"),
        key=lambda p: int(p.name.rsplit("split", 1)[1]),
    )
    ggma_bytes = b"".join(p.read_bytes() for p in ggma_parts) if ggma_parts else (data_dir / "globalgamemanagers.assets").read_bytes()
    lines = []
    for obj in UnityPy.load(ggma_bytes).objects:
        if obj.type.name != "MonoScript":
            continue
        t = obj.read_typetree(check_read=False)
        asm = t.get("m_AssemblyName", "")
        if asm.endswith(".dll"):
            asm = asm[:-4]
        ns = t.get("m_Namespace", "")
        cls = t.get("m_ClassName", "")
        lines.append(f"{asm}\t{ns}\t{cls}\t{obj.path_id}\n")
    lines.sort()
    (out_dir / "android-scripts.txt").write_text("".join(lines), encoding="utf-8")

    # 4. Remove APK's globalgamemanagers and level0 so Unity loads converted ones from OBB
    if strip_apk_files:
        for rem in ("globalgamemanagers", "level0"):
            p = data_dir / rem
            if p.exists():
                p.unlink()

    print(
        f"Built opends-direct pack in {out_dir}: "
        f"{len(entries)} shaders ({shaders_bin.stat().st_size:,} B), "
        f"{len(GGM_KEEP_PIDS)} ggm parts ({len(gbuf):,} B), "
        f"{len(lines)} MonoScripts"
    )


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--shader-bundle", type=Path, required=True)
    ap.add_argument("--data-dir", type=Path, required=True)
    ap.add_argument("--out-dir", type=Path, required=True)
    ap.add_argument("--strip-apk-files", action="store_true")
    args = ap.parse_args()
    build_pack(args.shader_bundle, args.data_dir, args.out_dir, args.strip_apk_files)


if __name__ == "__main__":
    main()
