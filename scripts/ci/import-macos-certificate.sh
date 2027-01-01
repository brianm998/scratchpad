#!/usr/bin/env bash
set -euo pipefail
: "${MACOS_CERTIFICATE_P12:?Missing release secret MACOS_CERTIFICATE_P12}"
: "${MACOS_CERTIFICATE_PASSWORD:?Missing release secret MACOS_CERTIFICATE_PASSWORD}"
: "${APPLE_TEAM_ID:?Missing release variable APPLE_TEAM_ID}"

keychain="$RUNNER_TEMP/scratchpad.keychain-db"
password=$(openssl rand -hex 32)
echo "::add-mask::$password"
security create-keychain -p "$password" "$keychain"
security set-keychain-settings -lut 3600 "$keychain"
security unlock-keychain -p "$password" "$keychain"
p12=$(mktemp)
trap 'rm -f "$p12"' EXIT
printf '%s' "$MACOS_CERTIFICATE_P12" | base64 -D > "$p12"
security import "$p12" -f pkcs12 -k "$keychain" -P "$MACOS_CERTIFICATE_PASSWORD" -T /usr/bin/codesign
security set-key-partition-list -S apple-tool:,apple:,codesign: -s -k "$password" "$keychain" >/dev/null

# codesign does not search a --keychain file to resolve the signing identity's
# certificate chain unless it is also on the user's keychain search list
# (man codesign). Prepend the new keychain, keeping the existing entries; the
# default keychain stays untouched. The unquoted expansion is deliberate: one
# word per keychain path.
existing=$(security list-keychains -d user | tr -d '"' | xargs)
security list-keychains -d user -s "$keychain" $existing

# Compose and jpackage add the Developer ID Application prefix themselves.
identity=$(security find-identity -v -p codesigning "$keychain" |
  awk -F'"' -v team="$APPLE_TEAM_ID" '$2 ~ /^Developer ID Application: / && index($2, "(" team ")") {
    sub(/^Developer ID Application: /, "", $2); print $2
  }')
if [[ -z "$identity" || "$identity" == *$'\n'* ]]; then
  echo 'Expected exactly one valid Developer ID Application identity for APPLE_TEAM_ID' >&2
  exit 1
fi
printf 'identity=%s\nkeychain=%s\n' "$identity" "$keychain" >> "$GITHUB_OUTPUT"
