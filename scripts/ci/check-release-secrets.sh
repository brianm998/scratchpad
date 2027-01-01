#!/usr/bin/env bash
# Fail before any build starts when a signing secret or variable is missing.
# The Release workflow runs this as its first job, so a missing value costs
# seconds instead of a full test matrix and package run. It never prints a
# value: only the name of what is missing.
set -euo pipefail

secrets=(MACOS_CERTIFICATE_P12 MACOS_CERTIFICATE_PASSWORD APPLE_ID APPLE_APP_PASSWORD)
variables=(APPLE_TEAM_ID)

missing=()
for name in "${secrets[@]}"; do
  if [[ -z "${!name:-}" ]]; then
    missing+=("Missing release secret $name")
  fi
done
for name in "${variables[@]}"; do
  if [[ -z "${!name:-}" ]]; then
    missing+=("Missing release variable $name")
  fi
done

if ((${#missing[@]})); then
  printf '%s\n' "${missing[@]}" >&2
  exit 1
fi