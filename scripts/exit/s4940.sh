#!/bin/bash
# Exit test for task #4962: the Release workflow lists a draft's assets by
# release id, because GitHub serves no assets under a tag path, and the offline
# fixtures refuse a tag's assets the way GitHub does. Nothing in shared or
# desktopApp reads these scripts, so the Gradle suite proves nothing here; the
# offline checks are the workflow lint and the Ruby fixtures, which run the
# publish step and the listing step without GitHub.
set -eu
cd "$(dirname "$0")/../.."

bash -n scripts/ci/release-gate.sh
actionlint .github/workflows/ci.yml .github/workflows/test.yml \
  .github/workflows/package.yml .github/workflows/release.yml
ruby scripts/test-package.rb

# No workflow and no CI script may ask for the assets of a tag again: that
# path answers 404, so the first real build would fail after a good upload.
if grep -Rno 'releases/tags/[^ ]*/assets' .github scripts/ci; then
  echo 'A workflow or a CI script asks for the assets of a tag' >&2
  exit 1
fi

echo 'ok: s4940 exit checks passed'