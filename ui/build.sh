#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
repo=${CND_REPO:-../copeanddrag}
core=${CORE_REPO:-../spytial-core}
rev=7f51f06190db7ed24c651716f1308f72402f6903
mkdir -p build
stage=$(mktemp -d "$PWD/build/cnd.XXXXXXXX")
trap 'rm -rf "$stage"' EXIT
git -C "$repo" archive "$rev" | tar -x -C "$stage"
ln -s "$(cd "$repo/node_modules" && pwd)" "$stage/node_modules"
cp ui/AlloyConnection.ts "$stage/packages/sterling-connection/src/"
if [ -f "$core/src/vendor/d3.v4.min.js" ]; then
  cp "$core/src/vendor/d3.v4.min.js" "$stage/"
else
  curl -fsSL "https://raw.githubusercontent.com/sidprasad/spytial-core/4de6b23c9ffaf925f7a84f0319b26b4f09a0e239/src/vendor/d3.v4.min.js" -o "$stage/d3.v4.min.js"
fi
echo "8585db4092b8a9d26201e0d58e343d1b40fa034c4b9c343878923d7649bb1699  $stage/d3.v4.min.js" | shasum -a 256 -c -
(cd "$stage" && patch -s -p1 < ../../patches/copeanddrag.patch && node node_modules/webpack/bin/webpack.js --env provider=alloy --stats errors-warnings)
cp "$stage/d3.v4.min.js" "$stage/dist/"
rm -rf build/web
mv "$stage/dist" build/web
