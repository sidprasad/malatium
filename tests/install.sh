#!/bin/bash
# Exercise the shipped installer against the ZIP from this build, without a GUI.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export HOME="$tmp/test home" JAVA_HOME="$tmp/jdk" RELEASE="$PWD/dist"
export PATH="$tmp:$PATH"
mkdir -p "$JAVA_HOME/bin"
cat > "$tmp/curl" <<'CURL'
#!/bin/bash
set -eu
url=${!#}
file=${url##*/}
[[ "$url" == "https://github.com/sidprasad/malatium/releases/latest/download/$file" ]] || exit 1
if [[ ${FAIL_DOWNLOAD:-} == "$file" ]]; then
  echo "simulated download failure for $file" >&2
  exit 22
fi
case "$file" in
  install.sh|Malatium.zip.sha256) cat "$RELEASE/$file" ;;
  Malatium.zip)
    while [[ "$1" != -o ]]; do shift; done
    cp "$RELEASE/$file" "$2" ;;
  *) exit 1 ;;
esac
CURL
cat > "$JAVA_HOME/bin/java" <<'JAVA'
#!/bin/bash
if [[ "$1" == -version ]]; then echo 'openjdk version "17.0.1"' >&2; exit; fi
printf '%s\n' "$@" > "$HOME/arguments"
JAVA
chmod +x "$tmp/curl" "$JAVA_HOME/bin/java"

# Run exactly what a first-time user copies, with no launcher on PATH.
first_run=$(awk '/^```sh$/ { copy=1; next } copy && /^```$/ { exit } copy' README.md)
for shell in bash zsh; do
  command -v "$shell" >/dev/null || continue
  (
    export HOME="$tmp/first install $shell"
    mkdir -p "$HOME"
    for file in install.sh Malatium.zip.sha256 Malatium.zip; do
      if FAIL_DOWNLOAD=$file "$shell" -c "$first_run" >"$tmp/log" 2>&1; then exit 1; fi
      grep -Fq "simulated download failure for $file" "$tmp/log"
      if grep -Eq 'Installed Malatium|[Nn]o such file or directory' "$tmp/log"; then exit 1; fi
      [[ ! -e "$HOME/.local/bin/malatium" && ! -e "$HOME/arguments" ]]
    done
    "$shell" -c "$first_run" >"$tmp/log"
    grep -Fq "Installed Malatium $(cat VERSION)" "$tmp/log"
    [[ $("$HOME/.local/bin/malatium" --version) == "Malatium $(cat VERSION)" ]]
    printf '%s\n' -jar "$HOME/.local/share/malatium/$(cat VERSION)/dist/Malatium.jar" gui | diff - "$HOME/arguments"
    echo "PASS  README first run and download failures in $shell"
  )
done

export PATH="$HOME/.local/bin:$PATH"
# Simulate upgrading from an older install without touching its files.
previous="$HOME/.local/share/malatium/0.0.1"
mkdir -p "$previous" "$HOME/.local/bin"
echo 'old model' > "$previous/mine.als"
ln -s "$previous/Launch-Alloy.command" "$HOME/.local/bin/malatium"
bash < dist/install.sh
grep -Fxq 'old model' "$previous/mine.als"
[[ ! -e "$HOME/arguments" ]]
[[ $(malatium --version) == "Malatium $(cat VERSION)" ]]
root="$HOME/.local/share/malatium/$(cat VERSION)"
jar="$root/dist/Malatium.jar"
cmp "$jar" dist/Malatium.jar
malatium
printf '%s\n' -jar "$jar" gui | diff - "$HOME/arguments"
malatium "my model.als"
printf '%s\n' -jar "$jar" gui "my model.als" | diff - "$HOME/arguments"

echo 'sig A {}' > "$root/mine.als"
bash < dist/install.sh
grep -Fxq 'sig A {}' "$root/mine.als"
export RELEASE="$tmp"
cp dist/Malatium.zip.sha256 "$tmp/"
echo 'corrupt' > "$tmp/Malatium.zip"
if bash < dist/install.sh 2>"$tmp/error"; then exit 1; fi
grep -q 'SHA-256' "$tmp/error"
cmp "$jar" dist/Malatium.jar
[[ $(malatium --version) == "Malatium $(cat VERSION)" ]]
echo 'PASS  install, launch arguments, reinstall and failed update'
