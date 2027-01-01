#!/usr/bin/env bash
# Print the installer version for a tag push or a manual dry run, and the build
# number on a second line when the tag or the dispatch input carries one.
set -eu
case "$GITHUB_EVENT_NAME" in
  push) tag=$GITHUB_REF_NAME ;;
  workflow_dispatch)
    tag=v$VERSION
    if [[ -n ${BUILD:-} ]]; then
      tag=$tag-$BUILD
    fi
    ;;
  *) echo "Unexpected release event" >&2; exit 1 ;;
esac

if [[ ! $tag =~ ^v([1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,4})(-[1-9][0-9]*)?$ ]] ||
   (( BASH_REMATCH[1] > 255 || BASH_REMATCH[2] > 255 || BASH_REMATCH[3] > 65535 )); then
  echo 'Expected tag vX.Y.Z or vX.Y.Z-B (dry run X.Y.Z with an optional build), X=1..255, Y=0..255, Z=0..65535 without leading zeros, B=1.. without leading zeros. Got: '"$tag" >&2
  exit 1
fi
echo "${BASH_REMATCH[1]}.${BASH_REMATCH[2]}.${BASH_REMATCH[3]}"
if [[ -n ${BASH_REMATCH[4]:-} ]]; then
  echo "${BASH_REMATCH[4]#-}"
fi