#!/bin/bash
set -euo pipefail
root=$(cd "$(dirname "$0")" && pwd)
if [ "$#" -eq 0 ]; then set -- "$root/examples/placement.als"; fi
runtime=java
if [ -x /usr/libexec/java_home ]; then
  home=$(/usr/libexec/java_home -v '17+' 2>/dev/null || true)
  if [ -x "$home/bin/java" ]; then runtime="$home/bin/java"; fi
fi
exec "$runtime" -jar "$root/dist/Malatium.jar" gui "$@"
