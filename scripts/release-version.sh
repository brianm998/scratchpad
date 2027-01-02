#!/usr/bin/env bash
# Print the release version for a workflow dispatch, and the build number on
# a second line when the build input carries one. VERSION is any valid semantic
# version (https://semver.org, 2.0.0), without a leading v: 0.1.0, 1.0.0-rc.1
# and 1.0.0+5 all pass. BUILD is a positive integer. The tag a real build runs
# on is v{version}-{build}, or v{version} without a build; the check job
# compares it to the dispatched ref.
#
# The installers' own version fields take numbers only, so
# desktopApp/build.gradle.kts gives them the X.Y.Z part.
set -eu
# Keep the character ranges below ASCII in every locale.
export LC_ALL=C

number='(0|[1-9][0-9]*)'
# A pre-release identifier is a number without leading zeros, or has a non-digit.
pre='(0|[1-9][0-9]*|[0-9]*[a-zA-Z-][0-9a-zA-Z-]*)'
meta='[0-9a-zA-Z-]+'
semver="^$number\.$number\.$number(-$pre(\.$pre)*)?(\+$meta(\.$meta)*)?$"

if [[ ! ${VERSION:-} =~ $semver ]]; then
  echo "Expected a semantic version such as 0.1.0, 1.2.3 or 1.0.0-rc.1, without a leading v. Got: ${VERSION:-}" >&2
  exit 1
fi
if [[ -n ${BUILD:-} && ! $BUILD =~ ^[1-9][0-9]*$ ]]; then
  echo "Expected a positive build number without leading zeros. Got: $BUILD" >&2
  exit 1
fi

echo "$VERSION"
if [[ -n ${BUILD:-} ]]; then
  echo "$BUILD"
fi
