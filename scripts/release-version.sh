#!/usr/bin/env bash
# Print the installer version for a workflow dispatch, and the build number on
# a second line when the build input carries one. The tag a real build runs on
# is built here the same way, v{version}-{build} or v{version} without a
# build; the check job compares it to the dispatched ref.
set -eu
tag=v$VERSION
if [[ -n ${BUILD:-} ]]; then
  tag=$tag-$BUILD
fi

if [[ ! $tag =~ ^v([1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,4})(-[1-9][0-9]*)?$ ]] ||
   (( BASH_REMATCH[1] > 255 || BASH_REMATCH[2] > 255 || BASH_REMATCH[3] > 65535 )); then
  echo 'Expected tag vX.Y.Z or vX.Y.Z-B (dispatch version X.Y.Z with an optional build B), X=1..255, Y=0..255, Z=0..65535 without leading zeros, B=1.. without leading zeros. Got: '"$tag" >&2
  exit 1
fi
echo "${BASH_REMATCH[1]}.${BASH_REMATCH[2]}.${BASH_REMATCH[3]}"
if [[ -n ${BASH_REMATCH[4]:-} ]]; then
  echo "${BASH_REMATCH[4]#-}"
fi