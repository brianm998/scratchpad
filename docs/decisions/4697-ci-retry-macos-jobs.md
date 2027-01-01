# 4697 — One retry for a CI run a macOS runner blip lost

The `package (macos-x64)` job failed on `main` at 77af75b with "The hosted
runner lost communication with the server" while every other job of the run was
green and the same job was green at d60c9da; older runs also recorded "The job
was not acquired by Runner of type hosted even after multiple attempts" and
macOS capacity warnings. MASON's CI watch gates on the whole `ci.yml`
(`4627-ci-watch-gate.md`), so such a blip keeps the base card red. The owner's
ticket weighed two answers — one retry for macOS jobs, or moving macOS
packaging to a self-hosted runner. The retry was taken; the stage note is
`docs/stages/s4944.md`.

**One retry per run, macOS jobs only.** `.github/workflows/ci-retry.yml` is
triggered by `workflow_run` when the CI workflow completes, and its job runs
only when the run's conclusion is `failure`. `scripts/ci/ci-retry.sh` reruns
the run's failed jobs (`gh run rerun <run id> --failed`) only when the head
branch is `main`, the run is on its first attempt (`run_attempt` 1), and at
least one job whose name contains "macos" (case-insensitive) concluded
`failure`. The attempt limit bounds every outcome: a real macOS failure is
retried at most once and then stays red for the owner to read, and a second
blip never starts a third round.

**Why a separate `workflow_run` workflow.** A follow-up job inside the run
would have to rerun a run that is still in progress; the `workflow_run`
trigger fires after the run has completed, the documented way to react to a
completed run. A step-level retry action was not taken either: a runner that
loses communication takes the whole job with it, and no step inside it can
retry. The watch covers the CI workflow alone — a release blip is rerun by
hand or by MASON's watch, and a release rerun touches the signing steps and
the draft and its assets (`4663-release-secrets-and-step-markers.md`,
`4673-mason-owns-the-release-draft.md`); the README already tells the owner
to re-run failed jobs when a release was a flake.

**Why not a self-hosted runner.** No macOS self-hosted runner is registered
for this repository's Actions, and MASON's Macs run the gradle suite and the
app build (`4499-apple-silicon-work-on-mason-macs.md`) but are not GitHub
runners. Registering one is infrastructure outside this repository, and
packaging and signing would then depend on that machine being up; the one
retry stays inside the repository, is fixture-tested, and leaves the releases
where they are.

**The markers are `::ci-retry`, not release-step.** The five `::release-step`
names are fixed and asserted by `scripts/test-package.rb` (4663). The retry
workflow and its script print `::ci-retry skip|start|done|fail` lines with
`run=` and reason fields instead, and the fixtures assert that neither retry
file prints a release-step marker.

**Permissions.** `contents: read` and `actions: write` belong to ci-retry.yml
alone; release.yml's top-level `contents: read` and its publish-only write
(4663) are untouched. Every skip path prints its marker and exits before any
`gh` call, so the restricted token of a fork pull request's run is never used.