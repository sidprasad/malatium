#!/bin/bash
# Rebuild Malatium from the upstream Analyzer and matching Java sources.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/base build/patched dist
upstream=794226dd07b536fe35c5ca44b529417183cd629b
base="https://raw.githubusercontent.com/AlloyTools/org.alloytools.alloy/$upstream/org.alloytools.alloy"
if [ ! -f build/alloy.jar ]; then
  if [ -n "${ALLOY_JAR:-}" ]; then cp "$ALLOY_JAR" build/alloy.jar
  else curl -fSL "https://github.com/AlloyTools/org.alloytools.alloy/releases/download/v6.2.0/org.alloytools.alloy.dist.jar" -o build/alloy.jar; fi
fi
for file in SimpleReporter.java SimpleGUI.java AlloyTextDocumentService.java CompModule.java; do
  folder=application/src/main/java/edu/mit/csail/sdg/alloy4whole
  if [ "$file" = CompModule.java ]; then folder=core/src/main/java/edu/mit/csail/sdg/parser; fi
  if [ "$file" = AlloyTextDocumentService.java ]; then folder=lsp/src/main/java/org/alloytools/alloy/lsp/provider; fi
  [ -f "build/base/$file" ] || curl -fsSL "$base.$folder/$file" -o "build/base/$file"
  cp "build/base/$file" build/patched/
done
shasum -a 256 -c <<'END'
6b8c1cb5bc93bedfc7c61435c4e1ab6e688a242dc702a394628d9a9801edb78d  build/alloy.jar
c5862d6de436857d01451643173a85df4e2916f9695f0bf8b863d37a48b258df  build/base/SimpleGUI.java
bd8c7ca106f10248aa320795a48febe7ce9f87f8b15bcce55e0e0e49ba86e47c  build/base/SimpleReporter.java
e9949526e46e6330272522ffbb657379d002450dbc4d62d773a94b76855a174b  build/base/CompModule.java
END
(cd build/patched && patch -s -p1 < ../../patches/alloy.patch)
if [ "${1:-}" = --ui ] || [ ! -f build/web/index.html ]; then ./ui/build.sh; fi
rm -rf build/classes
mkdir -p build/classes
javac -encoding UTF-8 --release 17 -proc:none -sourcepath build/patched -cp build/alloy.jar -d build/classes src/*.java build/patched/*.java
cp NOTICE.txt build/web/NOTICE.txt
cp build/alloy.jar build/Malatium.jar
# Remove obsolete anonymous inner classes from the old viewer callbacks.
zip -qd build/Malatium.jar 'edu/mit/csail/sdg/alloy4whole/SimpleGUI$*.class' \
  'org/alloytools/alloy/lsp/provider/AlloyTextDocumentService$*.class'
jar --update --file build/Malatium.jar -C build/classes . -C build web
mv build/Malatium.jar dist/

