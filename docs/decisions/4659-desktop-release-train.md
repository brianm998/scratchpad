# 4659 — The desktop release train: its tag, its tag-only version and build, its scope

`.mason/release.toml` now declares one train, `desktop`, for the ScratchPad
desktop app. The choices in it, and the two the ticket's own facts forced, are
recorded here. The stage note is `docs/stages/s4906.md`.

**The tag is `v{version}-{build}`**, the owner's choice on 2026-12-31: two
builds of one version never share a tag, and a second build of `1.0.0` is
`v1.0.0-2`, not a moved `v1.0.0`. MASON's tag pattern needs both placeholders
(`crates/releases/src/pattern.rs:85`), so a version-only pattern was never an
option for the train. No `legacy_tags` are declared: the repository has no
tags yet, so there is no history to read.

**The version and the build number live in the tag alone** —
`branch_model = "tag-only"`, `[train.version]` with `scheme = "semver"` and no
`files`, `[train.build]` with `input = "build"` and `floor = 0`. Nothing is
bumped and nothing is rewritten at release time: `gradle.properties:4`
(`scratchpad.version=1.0.0`) stays the local default for hand runs, and a
release passes the version to Gradle with `-Pscratchpad.version`
(`.github/workflows/package.yml:71`, consumed at
`desktopApp/build.gradle.kts:50`). Two consequences were accepted:

- The first build's default version is `0.1.0`, not `1.0.0`, until the owner
  passes one or a tag exists: with no version file to read, MASON's fallback
  is `0.1.0` (`crates/releases/src/history.rs:172-180`). `1.0.0` remains what
  a hand run of `./gradlew` packages.
- The build counter starts at 1 and never resets: `next_build` is the highest
  of the tags' build numbers, MASON's records and the floor, plus one
  (`history.rs:206-213`), and there is no store and no auto-updater that would
  have to carry a second number.

`[train.build]` had to name `files` or `input` (the parser refuses the table
without one, `crates/releases/src/config.rs:816-848`). No file in this project
carries a build number, so `input = "build"` is the honest spelling — the one
MASON's own train uses — and the name is only read for display today; the
counter comes from the tags. `[train.github]` names no `build` input because
release.yml declares none; it names the `version` input release.yml does
declare (release.yml:7-11).

**`dry_run = "dry_run"` is declared although release.yml has no such input.**
It names the input that would carry the flag, so the dry run is supported the
moment the workflow declares it; a dispatched run creates no tag and no
release anyway, because `publish` is push-only (release.yml:57). Omitting the
name would leave MASON nothing to pass when it is added. Task #4909 declares
the input while it teaches the version script the build suffix.

**The scope is everything except `.mason/**`, `docs/**` and the two Gradle test
roots** (`desktopApp/src/test/**`, `shared/src/jvmTest/**` — the only test
source sets the project has). A docs-only landing, including this record and
its stage note, is not a release change, so it does not make a build
releasable.

**`github-draft` is the only destination.** There is no store and no
auto-updater, and the `notarized` kind was not taken: the workflow signs and
notarizes the macOS installers itself (release.yml passes `sign: true`;
package.yml runs `scripts/ci/notarize-macos.sh`), so there is no separate
notarization upload for MASON to confirm. The expected assets are the five
files `.github/workflows/release.yml:78-80` attaches — the four installers
named in `docs/decisions/4373-installer-names.md:6-9` and built by package.yml's
matrix, plus `SHA256SUMS.txt`.

**No `secrets` list.** The train lists none: `releasable` judges only names a
train lists, the owner has confirmed the four signing secrets and `APPLE_TEAM_ID`
exist (task #4912, closed with no change), and checking secrets first is
task #4910's, which may add the list to this file later. The notes are
`changelog` (the documented default) and are written by MASON, not by the
workflow, which only uploads; task #4911 takes the workflow's generated notes
out of the draft.

**The known conflict is filed, not hidden.** `scripts/release-version.sh:10`
accepts only a bare `vX.Y.Z` tag, so the first `v{version}-{build}` tag push
fails release.yml's `check` job. This ticket changes no workflow or script, so
the fix is task #4909. Until it lands, MASON-driven builds die at `check` and
the manual flow the README documents (`vX.Y.Z` tags) keeps working; those
manual tags do not match the train's pattern, so MASON does not read them as
builds of the train.

**Resolved by task #4909.** `scripts/release-version.sh` now accepts a
`vX.Y.Z-B` tag and prints the build number on a second line, so a train tag
pushes cleanly; see
`docs/decisions/4671-release-tag-build-suffix.md`.