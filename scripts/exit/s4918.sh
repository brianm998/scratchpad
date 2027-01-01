#!/bin/bash
# Exit test for task #4918: scripts/release-version.sh accepts a dispatch's
# version and its optional build input and prints the version and the build on
# two lines (one line without a build); the v{version}-{build} tag a real build
# runs on is built here the same way, release.yml passes both through and takes
# the build and dry_run dispatch inputs, and the installer names stay
# version-only. Nothing in shared or desktopApp reads this script, so the
# Gradle suite proves nothing here; the offline checks are the shell syntax, the
# workflow lint and the Ruby fixtures, which run the script and the publish step
# without GitHub.
set -eu
cd "$(dirname "$0")/../.."

bash -n scripts/release-version.sh
actionlint .github/workflows/ci.yml .github/workflows/test.yml \
  .github/workflows/package.yml .github/workflows/release.yml
ruby scripts/test-package.rb

# The ticket's exit test: a build input prints 1.2.3 then 4.
two=$(GITHUB_EVENT_NAME=workflow_dispatch VERSION=1.2.3 BUILD=4 bash scripts/release-version.sh)
[ "$two" = "$(printf '1.2.3\n4')" ] || { echo 'Wrong output for version 1.2.3 build 4' >&2; exit 1; }

# A version-only input keeps the one-line contract.
one=$(GITHUB_EVENT_NAME=workflow_dispatch VERSION=1.0.0 bash scripts/release-version.sh | wc -l | tr -d ' ')
[ "$one" = 1 ] || { echo 'A version-only input printed more than one line' >&2; exit 1; }

echo 'ok: s4918 exit checks passed'