#!/usr/bin/env bash
# Usage: smoke-linux.sh <package.deb>
set -euo pipefail
source "$(dirname "$0")/smoke-common.sh"
deb=${1:?usage: smoke-linux.sh <package.deb>}
deb=$(realpath "$deb")

# xdg-desktop-menu in the package's postinst needs a writable system menu
# directory, which the headless GitHub runner lacks.
sudo mkdir -p /usr/share/desktop-directories
sudo apt-get install -y xvfb "$deb"
name=$(dpkg-deb -f "$deb" Package)
exe=$(dpkg -L "$name" | grep -E '/bin/[^/]+$' | head -n 1)
[[ -x "$exe" ]] || { echo "error: no launcher found in package $name" >&2; exit 1; }
echo "Launcher: $exe"
check_license "$(dirname "$(dirname "$exe")")"
smoke_start_and_check "$(mktemp)" xvfb-run -a "$exe"
