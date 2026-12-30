#!/usr/bin/env bash
# Usage: smoke-windows.sh <package.msi>   (run from Git Bash)
set -euo pipefail
source "$(dirname "$0")/smoke-common.sh"
msi=${1:?usage: smoke-windows.sh <package.msi>}
msi_win=$(cygpath -w "$(realpath "$msi")")
log=$(mktemp)
log_win=$(cygpath -w "$log")

# MSYS_NO_PATHCONV keeps Git Bash from rewriting the msiexec switches.
MSYS_NO_PATHCONV=1 msiexec /i "$msi_win" /qn /norestart /l*v "$log_win"

# Ask the installer where it put the files: its log records the install folder.
dir=$(tr -d '\r\0' < "$log" \
  | sed -n 's/.*Property(S): \(APPLICATIONFOLDER\|INSTALLDIR\|TARGETDIR\) = \(.*\)/\2/p' \
  | grep -v '^[A-Za-z]:\\$' | tail -n 1 || true)
if [[ -z "$dir" ]]; then
  echo "error: install folder not found in the msiexec log" >&2
  exit 1
fi
dir=$(cygpath -u "$dir")
exe=$(find "$dir" -maxdepth 2 -name '*.exe' ! -iname 'unins*' | head -n 1)
[[ -n "$exe" ]] || { echo "error: no exe under $dir" >&2; exit 1; }
echo "Launcher: $exe"
check_license "$dir"
smoke_start_and_check "$(mktemp)" "$exe"
