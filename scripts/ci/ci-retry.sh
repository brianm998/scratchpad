#!/usr/bin/env bash
# Give a completed CI run one more attempt when a macOS job went down with the
# hosted runner infrastructure (task #4964): GitHub's macOS machines lose
# communication with the server or sit in the capacity queue, and such a blip
# keeps the base card red although the same job is green elsewhere. The retry
# workflow (.github/workflows/ci-retry.yml) runs this when a CI run completes.
#
# The retry is one and narrow: a failure on main, on the run's first attempt,
# with a macOS job failed. `gh run rerun --failed` covers the failed jobs
# alone. A real failure gets at most the same one retry — the attempt guard
# stops a second round — and stays red for the owner to read. The markers are
# ci-retry, not the five release-step names, which belong to the release chain
# (docs/decisions/4663-release-secrets-and-step-markers.md).
set -euo pipefail

run_id=${RUN_ID:?RUN_ID must be set}
attempt=${RUN_ATTEMPT:?RUN_ATTEMPT must be set}
conclusion=${CONCLUSION:?CONCLUSION must be set}
branch=${HEAD_BRANCH:?HEAD_BRANCH must be set}
: "${GH_REPO:?GH_REPO must be set}"

skip() {
  echo "::ci-retry skip run=$run_id reason=$1"
  exit 0
}

[[ $conclusion == failure ]] || skip "conclusion-${conclusion}"
[[ $branch == main ]] || skip "branch-${branch}"
[[ $attempt == 1 ]] || skip "attempt-${attempt}"

# Only a macOS job earns the retry: the hosted macOS machines are the ones
# that lose communication or wait on capacity. A failed test, Linux or
# Windows job is a failure to read, not to rerun.
macos=$(gh api --paginate "repos/{owner}/{repo}/actions/runs/$run_id/jobs" |
  jq -r '.jobs[] | select(.conclusion == "failure") |
          select(.name | ascii_downcase | contains("macos")) | .name')
if [[ -z $macos ]]; then
  skip no-failed-macos-job
fi
count=$(printf '%s\n' "$macos" | wc -l | tr -d ' ')

echo "::ci-retry start run=$run_id macos_jobs=$count"
if gh run rerun "$run_id" --failed; then
  echo "::ci-retry done run=$run_id"
else
  echo "::ci-retry fail run=$run_id stage=rerun"
  exit 1
fi