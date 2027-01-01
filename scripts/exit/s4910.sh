#!/bin/bash
# Exit test for task #4910: the Release workflow fails on a missing signing
# secret before any build starts, prints the five step markers, and resumes a
# draft only when tag and built sha match. The offline checks are the workflow
# lint and the Ruby fixtures, which exercise the secrets script and the publish
# step without GitHub. ./gradlew test is unaffected by this change (no Kotlin,
# no Gradle file touched); the live dispatch test is the owner's manual check
# in docs/stages/s4910.md.
set -eu
cd "$(dirname "$0")/../.."

actionlint .github/workflows/ci.yml .github/workflows/test.yml \
  .github/workflows/package.yml .github/workflows/release.yml
ruby scripts/test-package.rb
echo 'ok: s4910 exit checks passed'