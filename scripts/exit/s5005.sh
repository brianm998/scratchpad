#!/bin/bash
# Exit test for task #5014: the temporary signing keychain is prepended to the
# user's keychain search list by scripts/ci/import-macos-certificate.sh, and a
# failed macOS Package step prints codesign's own error logs from
# desktopApp/build/compose/logs/. Nothing in shared or desktopApp reads these
# scripts, so the Gradle suite proves nothing here; the offline checks are the
# script syntax, the workflow lint and the Ruby fixtures, which run the import
# script against a stub security and the log step against fixture folders.
set -eu
cd "$(dirname "$0")/../.."

bash -n scripts/ci/import-macos-certificate.sh
actionlint .github/workflows/ci.yml .github/workflows/test.yml \
  .github/workflows/package.yml .github/workflows/release.yml
ruby scripts/test-package.rb

echo 'ok: s5005 exit checks passed'