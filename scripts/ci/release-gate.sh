#!/usr/bin/env bash
# Decide whether the publish job runs: only MASON's dispatch on the tag it cut
# (docs/decisions/4752-release-dispatch-only-trigger.md), which is a
# workflow_dispatch on a tag ref whose dry_run input is exactly false.
# Everything else stops after packaging: a dry run (true, empty or any other
# value), a dispatch on a branch, a push and any unknown event or ref type all
# set run=false, so nothing below can create or upload a release. Prints the
# upload start or skip marker and writes run=true|false to $GITHUB_OUTPUT.
set -eu

output=${GITHUB_OUTPUT:?GITHUB_OUTPUT must be set}

if [[ ${EVENT_NAME:-} != workflow_dispatch || ${REF_TYPE:-} != tag ]]; then
  echo "::release-step upload skip reason=event-${EVENT_NAME:-unknown}-ref-${REF_TYPE:-unknown}"
  echo 'run=false' >> "$output"
  exit 0
fi
# Fail closed on the flag: only the exact string false runs the publish job.
if [[ ${DRY_RUN:-} != false ]]; then
  echo '::release-step upload skip reason=dry-run'
  echo 'run=false' >> "$output"
  exit 0
fi
echo "::release-step upload start sha=${SHA:-}"
echo 'run=true' >> "$output"