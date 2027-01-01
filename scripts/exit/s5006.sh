#!/bin/bash
# Exit test for task #5015: the Release workflow's publish job ran a repository
# script without checking the repository out, so every run failed at its first
# step with exit 127 (run 53210874516). The publish job now checks the
# repository out as its first step, before the gate and before the artifact
# download, with persist-credentials false, and scripts/test-package.rb carries
# the check that catches this mistake in any workflow: a job whose run step uses
# a file of the repository must have an actions/checkout step before it. Nothing
# in shared or desktopApp reads these files, so the Gradle suite proves nothing
# here; the offline checks are the workflow lint and the Ruby fixtures.
set -eu
cd "$(dirname "$0")/../.."

actionlint .github/workflows/ci.yml .github/workflows/test.yml \
  .github/workflows/package.yml .github/workflows/release.yml \
  .github/workflows/ci-retry.yml
ruby scripts/test-package.rb

echo 'ok: s5006 exit checks passed'