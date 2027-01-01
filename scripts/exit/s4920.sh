#!/bin/bash
# Exit test for task #4911: the Release workflow never writes the draft's
# notes, stops after packaging on a dispatch or a dry run, declares the
# draft's assets, and splits pre-upload refusals from post-upload failures.
# Nothing in shared or desktopApp reads these scripts, so the Gradle suite
# proves nothing here; the offline checks are the workflow lint and the Ruby
# fixtures, which run the gate, the publish step and the listing step without
# GitHub.
set -eu
cd "$(dirname "$0")/../.."

bash -n scripts/ci/release-gate.sh
actionlint .github/workflows/ci.yml .github/workflows/test.yml \
  .github/workflows/package.yml .github/workflows/release.yml
ruby scripts/test-package.rb

echo 'ok: s4920 exit checks passed'