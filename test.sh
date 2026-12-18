#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
jar=dist/Malatium.jar
mkdir -p build/tests
javac --release 17 -proc:none -encoding UTF-8 -d build/tests -cp "$jar" tests/*.java
for name in SearchTest SignatureTest WorkerTest BridgeTest; do
  java -ea -Djava.awt.headless=true -Dorg.slf4j.simpleLogger.defaultLogLevel=warn \
    -cp "$jar:build/tests" "org.alloytools.counterfactual.$name"
done
python3 ui/demo.py
node tests/smoke.mjs
node tests/smoke.mjs --modular
node tests/smoke.mjs --filter
node tests/smoke.mjs --offline
if [ "${1:-}" = --http ]; then node tests/smoke.mjs --http; fi

