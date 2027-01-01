# 4673 — MASON owns the release draft and its notes

> Superseded in part by
> [4752](4752-release-dispatch-only-trigger.md) (owner's approval,
> 2027-01-01): a dispatch is no longer refused outright. MASON's dispatch on
> the tag it cut, with `dry_run` exactly false, is now the one run that
> publishes; a dry run, a dispatch on a branch and a pushed tag still cannot.
> The draft ownership, the notes, the markers, the permissions and the
> refusals below are unchanged.

The Release workflow no longer writes the draft's notes, and MASON owns the
draft and its notes. The stage note is `docs/stages/s4920.md`.

**Why.** This project lands directly on `main` with no pull requests
(`.mason/landing.toml`, `mode = "direct"`), so GitHub had nothing to
summarise and the notes `gh release create --generate-notes` produced were
empty. The draft is a release artefact MASON shepherds — it watches the run,
confirms the five files and writes the notes (`.mason/release.toml`,
`[train.notes]`, style `changelog`) — so the notes belong to MASON, not to a
flag on the workflow.

**What the workflow keeps and what it gives up.**

- `gh release create` carries no notes flag at all — no `--generate-notes`,
  `--notes`, `--notes-file` or `--notes-from-tag` — and no step writes or
  overwrites a body: the draft is created empty-bodied when the tag has no
  release, and `gh release upload --clobber`, which carries the files, never
  touches the notes, so a retry keeps them
  (`docs/decisions/4374-draft-releases.md`).
- The three-way decision keeps its shape: create when the tag has no release,
  upload with `--clobber` when it has a draft, refuse when the tag's release
  is published or ambiguous. A draft belongs to this run only when its tag
  and built sha both match (`--target "$SHA"` on create, `target_commitish
  == $SHA` on the draft branch), so a draft MASON creates must target the
  built commit.
- Publication stays with the owner: nothing in the workflow makes a build
  public, permissions stay top-level `contents: read` with write only on
  `publish`, and the published-release refusal is unchanged.

**Pre-upload from post-upload.** Every refusal that happens before anything
has left the runner — a missing installer, a failed releases lookup, a
published or ambiguous tag — exits non-zero with
`::release-step upload fail stage=pre-upload reason=…` and makes no `gh
release` call. Failures after the runner started shipping — a failed create,
a failed upload, a failed asset listing, a missing asset on the draft — carry
`stage=post-upload`. MASON can tell the two apart from the marker alone.

**The assets are declared.** After the upload a listing step reads the
draft's assets and prints one `::release-step upload assets name=… size=…`
marker per file, writes the same names as the `assets` step output (a JSON
array), then prints `::release-step upload done sha=… assets=<count>` when
the five expected files are all there, or names the first missing one and
fails. When the attach step failed, the listing still shows what reached the
draft but adds no done or fail line, so one run never tells MASON two
stories.

**The names come from the version, and the stop is explicit.** Asset names
carry the built version alone (`v1.0.0-1` attaches `ScratchPad-1.0.0-*`,
`docs/decisions/4671-release-tag-build-suffix.md`), never the tag's build
suffix. And the stop is no longer only implicit in the push event: the gate
moved to `scripts/ci/release-gate.sh`, which refuses a dispatch, a non-tag
ref and `dry_run=true` alike, so a manual run can never create or upload a
release whatever the event check says.