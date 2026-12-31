#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Recompile Mono methods using Unity's actual StandaloneLinux64 compiler inputs."""
import os
from pathlib import Path
import subprocess
import sys

root, editor = map(Path, sys.argv[1:])
project = root/'workspace'
managed = root/'player/OpenDS_Data/Managed'
fast = root/'fast'
fast.mkdir(exist_ok=True)
player = managed/'Assembly-CSharp.dll'
if not player.is_file() or not (managed/'OpenDS.Readback.dll').is_file():
    sys.exit("Run a complete Studio build before --quick.")
plans = []
for library in ('OpenDS.Readback', 'Assembly-CSharp'):
    candidates = sorted((project/'Library/Bee/artifacts').glob(f'*P.dag/{library}.rsp'),
                        key=lambda p: p.stat().st_mtime, reverse=True)
    for path in candidates:
        content = path.read_text()
        if '-define:UNITY_STANDALONE_LINUX\n' in content and '-define:OPENDS_STUDIO\n' in content:
            break
    else:
        sys.exit(f'No Linux Studio compiler arguments for {library}. Run a full build.')
    lines = [line for line in content.splitlines() if not line.startswith(('-out:', '-refout:'))]
    if library == 'Assembly-CSharp':
        sources = {p.name for p in (project/'Assets/OpenDS').glob('*.cs')}
        compiled = {Path(line.strip('"')).name for line in lines if line.startswith('"Assets/OpenDS/')}
        # New pure C# helpers may join the existing assembly. A new serialized
        # component or RuntimeInitializeOnLoadMethod still needs a full build.
        if compiled - sources:
            sys.exit('Studio script removed. Run a complete build.')
        lines.extend(f'"Assets/OpenDS/{name}"' for name in sorted(sources - compiled))
        lines = [f'-r:"{fast}/OpenDS.Readback.dll"' if line.endswith('/OpenDS.Readback.ref.dll"')
                 else line for line in lines]
    rsp = fast/f'{library}.rsp'
    output = fast/f'{library}.dll'
    rsp.write_text('\n'.join([f'-out:"{output}"', *lines])+'\n')
    plans.append((rsp, output))

data = editor.parent/'Data'
with (fast/'compile.log').open('w') as log:
    for rsp, output in plans:
        result = subprocess.run([data/'NetCoreRuntime/dotnet', data/'DotNetSdkRoslyn/csc.dll',
                                 '-noconfig', '@'+str(rsp)], cwd=project, stdout=log, stderr=subprocess.STDOUT)
        if result.returncode:
            log.flush()
            for line in (fast/'compile.log').read_text().splitlines():
                if 'error' in line:
                    print(line, file=sys.stderr)
            sys.exit(f'Compilation failed. See {log.name}')
for _, output in plans:
    os.replace(output, managed/output.name)
    if output.with_suffix('.pdb').exists():
        os.replace(output.with_suffix('.pdb'), managed/output.with_suffix('.pdb').name)
print("Updated Linux Mono player. Restart the player to use the new code.")
