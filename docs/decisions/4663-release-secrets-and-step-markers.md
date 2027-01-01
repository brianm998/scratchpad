# 4663 — Release secrets first, step markers, and tag+sha resume

Three rules for the Release workflow, recorded because a later task may
need to look them up. The stage note is `docs/stages/s4910.md`.

**Secrets first.** A `secrets` job is the first job of
`.github/workflows/release.yml`, and `check` needs it, so `test` and
`package` cannot start until it passes. It runs
`scripts/ci/check-release-secrets.sh`, which names every missing one of
`MACOS_CERTIFICATE_P12`, `MACOS_CERTIFICATE_PASSWORD`, `APPLE_ID`,
`APPLE_APP_PASSWORD` and `APPLE_TEAM_ID` before any runner builds anything,
in the same wording as `scripts/ci/import-macos-certificate.sh` and
`scripts/ci/notarize-macos.sh` ("Missing release secret NAME" / "Missing
release variable NAME"). A missing secret must cost seconds, not a full
matrix run, and a marker or error must never carry a secret's value: the
script prints names only, and `scripts/test-package.rb` fails a run that
echoes one. The job runs on a dispatch too — a dry run packages and signs
(`docs/decisions/4384-macos-signing.md`), so it needs the secrets as much as
a tag push does.

**Step markers.** MASON follows a run by printing
`::release-step <name> start|done|fail|skip [k=v…]` lines. The five names
are fixed and identical in every run, CI included: `secrets`, `version`
(release.yml), `test` (test.yml, field `os=`), `package` (package.yml,
field `target=`) and `upload` (release.yml, field `sha=`). The test and
package markers live inside the shared reusable workflows because a `uses:`
job has no steps of its own; matrix rows are told apart by their fields.
Do not rename a name or add one without updating `scripts/test-package.rb`,
which asserts the five literals.

**Resume by tag and sha.** The publish step matches a release by tag **and**
built sha, not by tag alone: `gh release create` passes `--target "$SHA"`,
and the `draft` branch of the three-way `new`/`draft`/`protected` decision
(`docs/decisions/4374-draft-releases.md`) additionally requires
`target_commitish == $SHA`. A reused tag whose draft came from another commit
refuses instead of latching onto a stale result; published, ambiguous,
wrong-sha, missing-`target_commitish` and API-error cases refuse as before.
The built sha is recorded as a `sha` output of the `check` job and as a
`sha=` marker field.

**The publish job is inert on a dispatch, not skipped.** To print
`::release-step upload skip` on a dry run, the `publish` job dropped its
job-level `if` and gained a `gate` step that prints `upload start sha=…` on
a tag push or `upload skip reason=…` otherwise; the download and create
steps run only when the gate sets `run=true`. The alternative — keeping the
job-level `if` — would print no marker at all on a dispatch, leaving MASON
unable to tell "skipped" from "not reached". Nothing became public: no
`draft: false`, no `make_latest`, no store or package publish step.
Permissions stay as before: top-level `contents: read`, write only on
`publish`.