# 4671 — The `v{version}-{build}` tag and the script's two-line output

> Superseded in part by
> [4752](4752-release-dispatch-only-trigger.md) (owner's approval,
> 2027-01-01): the `publish` gate no longer stays push-only. The Release
> workflow runs only on `workflow_dispatch`, and the gate runs `publish` only
> on MASON's dispatch on a tag ref with `dry_run` exactly false;
> `scripts/release-version.sh` reads the dispatch inputs, not the pushed tag.
> The tag form, the two-line output and the version-only installer names below
> are unchanged.

Three rules for release tags, recorded because a later task or a maintainer
may need to look them up. The stage note is `docs/stages/s4918.md`.

**The tag form.** A release tag is `vX.Y.Z-B`: the version and the build
number, with `X` 1-255, `Y` 0-255, `Z` 0-65535, no leading zeros in any of
the three, and `B` a positive integer with no leading zeros (`docs/decisions/4659-desktop-release-train.md`
records the owner's choice of 2026-12-31). A version-only tag `vX.Y.Z` stays
valid, so the tags already pushed keep working; MASON simply does not read them
as builds of the train. `v1.2.3-rc1`, `v1.2.3-0`, `v1.2.3-04` and `v01.2.3`
are all rejected: the suffix is a build number or nothing.

Two builds of one version then get two tags, so a failed build costs a new tag
instead of deleting and re-pushing the old one, which is what the README's
failure paragraph used to require.

**Installer names stay version-only.** The tag's build suffix never reaches a
filename: `v1.2.3-4` builds and attaches `ScratchPad-1.2.3-macos-arm64.dmg`,
`ScratchPad-1.2.3-macos-x64.dmg`, `ScratchPad-1.2.3-windows-x64.msi`,
`ScratchPad-1.2.3-linux-x64.deb` and `SHA256SUMS.txt`
(`docs/decisions/4373-installer-names.md`). In `release.yml` that means the
`publish` step names the files from the `version` output, not from `${TAG#v}`;
the tag still names the release.

**The script prints one or two lines.** `scripts/release-version.sh` prints
the version on the first line and the build number on a second line only when
the tag or the dispatch input carries one, so a single-line caller keeps
working and a caller that wants the build reads line two. `release.yml`'s
`check` job parses both lines and passes `version` and `build` on as job
outputs; `Gradle` still gets the plain version through `package.yml`. Its
`workflow_dispatch` takes `version` (required), an optional `build` and a
`dry_run` boolean that defaults to true, and the `publish` gate stays
push-only, so a dispatch cannot upload whatever `dry_run` says.

A malformed tag or build fails with one stderr line naming both accepted forms,
the bounds and the offending value, and exits non-zero — the same failure style
as before, because a misread tag becomes a wrongly named installer that users
download.

**Superseded in part, 2027-01-01 (owner): any semantic version is accepted.** The
bounds on `X`, `Y` and `Z` above, and the refusal of a pre-release such as
`1.2.3-rc1`, no longer apply: `scripts/release-version.sh` takes any valid semantic
version, `0.1.0` included, so a first release need not be called 1.0.0. The rules for
the build number and the two-line output stay. What follows from it:

- The installers' version fields take numbers only, so they get the `X.Y.Z` part;
  file names and the tag keep the full version. Installers of `1.0.0-rc.1` and `1.0.0`
  therefore look like the same version to Windows and to `apt`.
- Compose and jpackage refuse a macOS version that starts with 0.
  `desktopApp/build.gradle.kts` has them build `0.Y.Z` as `1.Y.Z` and overrides both
  version keys in `Info.plist` with the real one; `scripts/ci/smoke-macos.sh` checks
  the installed app.
- A version above `255.255.65535` passes the script and then fails in the Windows
  packaging job, before anything is uploaded.
- MASON itself still cuts only plain `X.Y.Z` versions. A tag such as `v1.0.0-4` reads
  as version `1.0.0`, build 4; the dispatch inputs, not the tag, decide.
