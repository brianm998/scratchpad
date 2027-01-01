#!/bin/bash
# Exit test for task #5009: the Release workflow runs only on workflow_dispatch
# — MASON's dispatch on the tag it cut — the publish gate runs only on a
# dispatch on a tag ref whose dry_run input is exactly false, and the check job
# fails a tag dispatch whose commit is not on main or whose tag does not match
# the version and build inputs. Nothing in shared or desktopApp reads these
# scripts, so the Gradle suite proves nothing here; the offline checks are the
# workflow lint and the Ruby fixtures, which run the gate, the version script
# and the check job's steps without GitHub.
set -eu
cd "$(dirname "$0")/../.."

bash -n scripts/ci/release-gate.sh
bash -n scripts/release-version.sh
actionlint .github/workflows/ci.yml .github/workflows/test.yml \
  .github/workflows/package.yml .github/workflows/release.yml
ruby scripts/test-package.rb

# A pushed tag must start nothing again: the workflow declares no tag trigger,
# and MASON's dispatch on the tag is the only run the gate lets publish.
if grep -n 'tags:' .github/workflows/release.yml; then
  echo 'release.yml must declare no tag trigger' >&2
  exit 1
fi

echo 'ok: s4999 exit checks passed'