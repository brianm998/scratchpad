# 4752 — workflow_dispatch is the Release workflow's only trigger

`workflow_dispatch` is now the only trigger of `.github/workflows/release.yml`
(the `push: tags: ['v*']` trigger is gone), and the publish gate runs only on
MASON's dispatch. The owner approved removing the tag-push trigger on
2027-01-01. The stage note is `docs/stages/s4999.md`.

**Why.** MASON's registration (`.mason/release.toml`, provider
`github-actions`, trigger `dispatch`) runs a real build like this: MASON
creates the draft release, pushes the `v{version}-{build}` tag, then dispatches
the workflow **on that tag** with `version`, `build` and `dry_run=false`, and
follows only that `workflow_dispatch` run. A dry run is dispatched on `main`
with `dry_run=true`, and no tag exists. The old workflow contradicted this in
both directions:

- the run MASON followed never published, because
  `scripts/ci/release-gate.sh` set `run=true` only for a `push` of a tag, and
- the tag push itself started a second full run — one the gate would have let
  publish — that MASON did not follow, so the first real build would have
  produced two runs and a release published by the wrong one.

One trigger removes the second run and makes the followed run the only one
that can publish.

**What the dispatch must now carry.** Since the event no longer proves the
ref, the `check` job proves it instead, before tests and packaging run:

- "Require tagged commit on main" runs whenever `github.ref_type == 'tag'`
  (it used to run only on `push`), so a tag dispatch is checked like the tag
  push it replaces.
- The `validate` step fails unless, on a tag ref, the ref name is exactly the
  tag built from the inputs (`v$VERSION-$BUILD`, or `v$VERSION` without a
  build), so a tag cannot get installers of another version.

**The gate fails closed.** `scripts/ci/release-gate.sh` sets `run=true` only
when the event is `workflow_dispatch`, the ref type is `tag`, and `DRY_RUN` is
exactly `false`. An empty or unknown `DRY_RUN`, a branch ref, a push or any
other event prints `::release-step upload skip reason=…` and sets
`run=false`. `scripts/release-version.sh` lost its `push` case: the dispatch
inputs are the only input to the version now.

**What does not change.** The tag form stays `vX.Y.Z-B` on a commit on `main`
(`docs/decisions/4671-release-tag-build-suffix.md`); MASON still owns the
draft and its notes and the workflow never writes a body
(`docs/decisions/4673-mason-owns-the-release-draft.md`); publication stays
with the owner; the markers, the permissions (`contents: write` on `publish`
alone) and the published-release refusal are unchanged. By hand, a release is
Run workflow on the tag with `dry_run` off — a hand-pushed tag starts nothing.