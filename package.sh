#!/bin/bash
# Run after build.sh and test.sh. Include only the runnable distribution.
set -euo pipefail
cd "$(dirname "$0")"
python3 - <<'PY'
from hashlib import sha256
from pathlib import Path
from shutil import copyfile
from zipfile import ZipFile, ZIP_DEFLATED

files = ['README.md', 'SEMANTICS.md', 'NOTICE.txt', 'VERSION', 'Launch-Alloy.command',
         'dist/Malatium.jar']
with ZipFile('build/Malatium.zip', 'w', compression=ZIP_DEFLATED) as archive:
    for path in [*map(Path, files), *sorted(Path('examples').glob('*.als'))]:
        archive.write(path, Path('Malatium') / path)
release = Path('build/Malatium.zip').replace('dist/Malatium.zip')
digest = sha256(release.read_bytes()).hexdigest()
Path('dist/Malatium.zip.sha256').write_text(f'{digest}  Malatium.zip\n')
copyfile('install.sh', 'dist/install.sh')
PY
