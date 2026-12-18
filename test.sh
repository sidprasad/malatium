#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
jar=dist/Malatium.jar
mkdir -p build/tests
javac --release 17 -proc:none -encoding UTF-8 -sourcepath tests -d build/tests -cp "$jar" tests/*.java
for name in SearchTest SignatureTest WorkerTest BridgeTest ProviderTest; do
  java -ea -Djava.awt.headless=true -Dorg.slf4j.simpleLogger.defaultLogLevel=warn \
    -cp "$jar:build/tests" "org.alloytools.counterfactual.$name"
done
