#!/bin/bash
# Run after build.sh and test.sh. Include only the runnable distribution.
set -euo pipefail
cd "$(dirname "$0")"
python3 ui/demo.py
python3 - <<'PY'
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

files = ['README.md', 'NOTICE.txt', 'VERSION', 'Launch-Alloy.command',
         'dist/Malatium.jar', 'dist/storage-demo.html']
with ZipFile('build/Malatium.zip', 'w', compression=ZIP_DEFLATED) as archive:
    for path in [*map(Path, files), *sorted(Path('examples').glob('*.als'))]:
        archive.write(path, Path('Malatium') / path)
Path('build/Malatium.zip').replace('dist/Malatium.zip')
PY
