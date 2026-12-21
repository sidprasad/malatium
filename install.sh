#!/bin/bash
# Install the latest Malatium release for this user.
set -euo pipefail

install_malatium() {
  local url=https://github.com/sidprasad/malatium/releases/latest/download
  local data="$HOME/.local/share/malatium" bin="$HOME/.local/bin"
  local launcher="$bin/malatium" version target expected actual tool
  for tool in curl unzip; do
    command -v "$tool" >/dev/null || { echo "Install $tool and try again." >&2; exit 1; }
  done
  if ! command -v sha256sum >/dev/null && ! command -v shasum >/dev/null; then
    echo "Install sha256sum or shasum to verify the Malatium download." >&2
    exit 1
  fi
  if [[ -e "$launcher" || -L "$launcher" ]]; then
    case "$(readlink "$launcher" || true)" in
      "$data/"*/Launch-Alloy.command) ;;
      *) echo "Refusing to replace $launcher. Move it aside first." >&2; exit 1 ;;
    esac
  fi

  mkdir -p "$data" "$bin"
  stage=$(mktemp -d "$data/.install.XXXXXXXX")
  trap 'rm -rf "$stage"' EXIT
  echo "Downloading Malatium…"
  if ! expected=$(curl -fsSL --retry 2 "$url/Malatium.zip.sha256") ||
     ! curl -fL --progress-bar --retry 2 -o "$stage/Malatium.zip" "$url/Malatium.zip"; then
    echo "Download failed. Check your connection and run the install command again." >&2
    exit 1
  fi
  echo "Verifying Malatium…"
  if command -v sha256sum >/dev/null; then
    actual=$(sha256sum < "$stage/Malatium.zip")
  else
    actual=$(shasum -a 256 < "$stage/Malatium.zip")
  fi
  if [[ "${actual%% *}" != "${expected%% *}" ]]; then
    echo "The Malatium download failed its SHA-256 check. Please retry." >&2
    exit 1
  fi

  unzip -q "$stage/Malatium.zip" -d "$stage"
  version=$(cat "$stage/Malatium/VERSION")
  if [[ ! "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] ||
     [[ ! -s "$stage/Malatium/dist/Malatium.jar" || ! -s "$stage/Malatium/Launch-Alloy.command" ]]; then
    echo "Incomplete Malatium release." >&2
    exit 1
  fi
  # Keep previous versions and any models the user saved alongside them.
  target="$data/$version"
  if [[ -e "$target" || -L "$target" ]]; then
    if [[ -L "$target" || ! -x "$target/Launch-Alloy.command" ]] ||
       ! cmp -s "$stage/Malatium/Launch-Alloy.command" "$target/Launch-Alloy.command" ||
       ! cmp -s "$stage/Malatium/dist/Malatium.jar" "$target/dist/Malatium.jar"; then
      echo "Existing files in $target differ. Move that directory aside first." >&2
      exit 1
    fi
  else
    chmod +x "$stage/Malatium/Launch-Alloy.command"
    mv "$stage/Malatium" "$target"
  fi
  ln -sfn "$target/Launch-Alloy.command" "$launcher"
  if [[ $("$launcher" --version) != "Malatium $version" ]]; then
    echo "Could not run $launcher. Check the error above before trying again." >&2
    exit 1
  fi
  echo "Installed Malatium $version."
  echo 'To open it later, run "$HOME/.local/bin/malatium"'
}

install_malatium
