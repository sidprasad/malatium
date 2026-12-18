#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
jar=dist/Malatium.jar
mkdir -p build/tests
javac --release 17 -proc:none -encoding UTF-8 -sourcepath tests -d build/tests -cp "$jar" tests/*.java
for name in SearchTest SignatureTest WorkerTest BridgeTest ViewerTest; do
  java -ea -Djava.awt.headless=true -Dorg.slf4j.simpleLogger.defaultLogLevel=warn \
    -cp "$jar:build/tests" "org.alloytools.counterfactual.$name"
done
python3 ui/demo.py
node tests/smoke.mjs
node tests/smoke.mjs --modular
node tests/smoke.mjs --filter
node tests/smoke.mjs --offline
node tests/smoke.mjs --sat
node tests/smoke.mjs --trace
node tests/smoke.mjs --meta
node tests/smoke.mjs --xml
if [ "${1:-}" = --http ]; then node tests/smoke.mjs --http; fi

