#!/usr/bin/env bash
# Usage: smoke-macos.sh <package.dmg>
set -euo pipefail
source "$(dirname "$0")/smoke-common.sh"
dmg=${1:?usage: smoke-macos.sh <package.dmg>}

mnt=$(mktemp -d)
dest=$(mktemp -d)
hdiutil attach "$dmg" -mountpoint "$mnt" -nobrowse -readonly
trap 'hdiutil detach "$mnt" -force >/dev/null 2>&1 || true' EXIT
app=$(find "$mnt" -maxdepth 2 -name '*.app' -print -quit)
[[ -n "$app" ]] || { echo "error: no .app in $dmg" >&2; exit 1; }
cp -R "$app" "$dest/"
installed="$dest/$(basename "$app")"
exename=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$installed/Contents/Info.plist")
exe="$installed/Contents/MacOS/$exename"
[[ -x "$exe" ]] || { echo "error: launcher $exe missing" >&2; exit 1; }
echo "Launcher: $exe ($(uname -m))"
if [[ ${SIGNED:-false} == true ]]; then
  codesign --verify --deep --strict "$installed"
  spctl --assess --type execute "$installed"
fi
check_license "$installed"
log=$(mktemp)
smoke_start_and_check "$log" "$exe"
# The picker is initialized at startup, but a JNA load failure is nonfatal.
if [[ ${SIGNED:-false} == true ]] && grep -F 'Native share unavailable:' "$log" >&2; then
  exit 1
fi
