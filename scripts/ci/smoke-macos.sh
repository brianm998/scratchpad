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
smoke_start_and_check "$(mktemp)" "$exe"
