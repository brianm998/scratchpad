# 4759 — a workflow job that runs a file of the repository checks it out first

Every job of every workflow in `.github/workflows/` that runs a file of the
repository (`scripts/…`, `./gradlew`, `.mason/…`) must have an
`actions/checkout` step before it: without one the runner starts in an empty
workspace and the run fails with "No such file or directory" at that step. The
`publish` job of `release.yml` broke exactly this way in dry run 53210874516
(exit 127 at `Gate`, `bash: scripts/ci/release-gate.sh: No such file or
directory`); it now checks the repository out as its first step. The stage note
is `docs/stages/s5006.md`, and `scripts/test-package.rb` enforces the rule for
every workflow, so a job that grows such a run step without a checkout fails
the fixtures.

**In `publish` the checkout is first, before the gate and before
`actions/download-artifact`, and it keeps no credentials
(`persist-credentials: false`).** The order matters in both directions:

- The gate runs `scripts/ci/release-gate.sh`, so the checkout must precede it.
- The download step brings the installers into the workspace, and checkout
  cleans the workspace — a checkout after the download would delete the
  installers before the attach step can hash and upload them. The fixtures
  assert this order, so moving the checkout later fails them.
- Nothing in the job pushes, so the checkout keeps no token; the job's
  `contents: write` permission is for the `gh` calls with `github.token`, not
  for git.

**What does not change.** The gate's rules (run=true only for a
`workflow_dispatch` on a tag with `dry_run` exactly `false`,
`docs/decisions/4752-release-dispatch-only-trigger.md`), the job's conditions,
the permissions (`contents: write` on `publish` alone) and the step markers are
untouched. Jobs that only call a reusable workflow (`ci.yml`, the `test` and
`package` jobs of `release.yml`) have no steps of their own and the rule does
not apply to them; the reusable workflows check themselves out.