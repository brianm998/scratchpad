#!/bin/bash
# Exit test for task #4964: a hosted macOS runner can lose communication with
# the server or go unacquired, which fails a CI run that would pass on another
# machine and keeps the base card red. The fix is a workflow and a script
# GitHub runs, not Gradle code: nothing in shared or desktopApp reads them, so
# the Gradle suite proves nothing here. The exit checks lint the workflow, run
# the retry script against a stubbed gh through the Ruby fixtures, and keep the
# five ::release-step markers and the public-release rule untouched.
set -eu
cd "$(dirname "$0")/../.."

bash -n scripts/ci/ci-retry.sh
actionlint .github/workflows/ci.yml .github/workflows/test.yml \
  .github/workflows/package.yml .github/workflows/release.yml \
  .github/workflows/ci-retry.yml
ruby scripts/test-package.rb

echo 'ok: s4944 exit checks passed'