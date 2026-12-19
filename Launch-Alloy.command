#!/bin/bash
set -euo pipefail
script=$0
# The installer links ~/.local/bin/malatium to the versioned launcher.
if [ -L "$script" ]; then script=$(readlink "$script"); fi
root=$(cd "$(dirname "$script")" && pwd)
if [ "${1:-}" = --version ]; then
  printf 'Malatium %s\n' "$(cat "$root/VERSION")"
  exit 0
fi
runtime=java
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  runtime="$JAVA_HOME/bin/java"
elif [ -x /usr/libexec/java_home ]; then
  home=$(/usr/libexec/java_home -v '17+' 2>/dev/null || true)
  if [ -n "$home" ] && [ -x "$home/bin/java" ]; then runtime="$home/bin/java"; fi
fi
if ! info=$("$runtime" -version 2>&1) || [[ ! $info =~ version\ \"([0-9]+) ]] || (( BASH_REMATCH[1] < 17 )); then
  echo 'Malatium needs Java 17 or later. Install it from https://adoptium.net/temurin/releases/?version=17' >&2
  exit 1
fi
exec "$runtime" -jar "$root/dist/Malatium.jar" gui "$@"
