#!/bin/bash
# Optional local copy. Leave the current Alloy installation and any existing project alone.
set -euo pipefail
cd "$(dirname "$0")"
target=${1:-"$HOME/Desktop/Malatium"}
mkdir -p "$target"
files=(.gitignore README.md SEMANTICS.md NOTICE.txt VERSION Launch-Alloy.command install.sh build.sh test.sh package.sh examples patches src tests ui)
for item in "${files[@]}" dist; do
  if [ -e "$target/$item" ] || [ -L "$target/$item" ]; then
    printf 'Already present: %s. No files copied.\n' "$target/$item" >&2
    exit 1
  fi
done
cp -Rp "${files[@]}" "$target/"
mkdir "$target/dist"
cp -p dist/Malatium.jar "$target/dist/"
printf 'Copied to %s. Open Launch-Alloy.command to start.\n' "$target"
