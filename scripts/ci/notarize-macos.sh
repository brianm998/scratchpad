#!/usr/bin/env bash
set -euo pipefail
dmg=${1:?Missing dmg}
: "${APPLE_ID:?Missing release secret APPLE_ID}"
: "${APPLE_APP_PASSWORD:?Missing release secret APPLE_APP_PASSWORD}"
: "${APPLE_TEAM_ID:?Missing release variable APPLE_TEAM_ID}"

auth=(--apple-id "$APPLE_ID" --password "$APPLE_APP_PASSWORD" --team-id "$APPLE_TEAM_ID")
# Keep credentials out of Gradle and check Apple's verdict even on a zero exit.
result=$(mktemp)
trap 'rm -f "$result"' EXIT
if ! xcrun notarytool submit "$dmg" "${auth[@]}" --wait --output-format json > "$result" ||
   ! jq -e '.status == "Accepted"' "$result" >/dev/null; then
  echo 'Apple notarization failed' >&2
  if id=$(jq -er '.id // empty' "$result"); then
    xcrun notarytool log "$id" "${auth[@]}" | jq '.issues' >&2
  fi
  exit 1
fi
xcrun stapler staple "$dmg"
xcrun stapler validate "$dmg"
