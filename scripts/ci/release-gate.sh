#!/usr/bin/env bash
# Decide whether the publish job runs: only a tag push that is not a dry run.
# A dispatch, a non-tag ref and a dry run all stop after packaging, so a manual
# run can never create or upload a release. Prints the upload start or skip
# marker and writes run=true|false to $GITHUB_OUTPUT.
set -eu

output=${GITHUB_OUTPUT:?GITHUB_OUTPUT must be set}

if [[ ${EVENT_NAME:-} != push || ${REF_TYPE:-} != tag ]]; then
  echo "::release-step upload skip reason=event-${EVENT_NAME:-unknown}"
  echo 'run=false' >> "$output"
  exit 0
fi
if [[ ${DRY_RUN:-} == true ]]; then
  echo '::release-step upload skip reason=dry-run'
  echo 'run=false' >> "$output"
  exit 0
fi
echo "::release-step upload start sha=${SHA:-}"
echo 'run=true' >> "$output"