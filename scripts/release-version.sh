#!/usr/bin/env bash
# Print the installer version for a tag push or a manual dry run.
set -eu
case "$GITHUB_EVENT_NAME" in
  push) tag=$GITHUB_REF_NAME ;;
  workflow_dispatch) tag=v$VERSION ;;
  *) echo "Unexpected release event" >&2; exit 1 ;;
esac

if [[ ! $tag =~ ^v([1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,4})$ ]] ||
   (( BASH_REMATCH[1] > 255 || BASH_REMATCH[2] > 255 || BASH_REMATCH[3] > 65535 )); then
  echo 'Expected tag vX.Y.Z (dry run X.Y.Z), X=1..255, Y=0..255, Z=0..65535 without leading zeros.' >&2
  exit 1
fi
echo "${tag#v}"
