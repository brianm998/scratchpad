# ScratchPad

A desktop app for capturing project ideas before they become a full prompt:
a title, a body, any attachments you drop in, a status, a priority and the
project it belongs to — all kept in a local SQLite database.

Built with Kotlin and Compose Multiplatform for macOS, Linux and Windows.

See [STARTUP.md](STARTUP.md) for the full specification and milestones.

## Install

Download the file for your system from the
[Releases page](https://github.com/brianm998/scratchpad/releases) (`X.Y.Z` is the
version). The macOS release installers are signed and notarized.

| System | File |
|--------|------|
| macOS, Apple Silicon (M1 or later) | `ScratchPad-X.Y.Z-macos-arm64.dmg` |
| macOS, Intel | `ScratchPad-X.Y.Z-macos-x64.dmg` |
| Windows (64-bit) | `ScratchPad-X.Y.Z-windows-x64.msi` |
| Linux (64-bit Debian/Ubuntu) | `ScratchPad-X.Y.Z-linux-x64.deb` |

To tell Apple Silicon from Intel, open the Apple menu → **About This Mac**. "Chip"
followed by Apple M1 (or later) means Apple Silicon; "Processor" followed by Intel
means Intel.

**macOS:** open the dmg and drag ScratchPad to Applications.

**Windows:** double-click the msi and follow the installer. Windows may show a
SmartScreen warning ("Windows protected your PC") because the installer is not
signed. Press **More info**, then **Run anyway**.

**Linux:** `sudo apt install ./ScratchPad-X.Y.Z-linux-x64.deb`, then start ScratchPad
from your application menu.

### Check the download

Each release also has `SHA256SUMS.txt`. Put it in the same folder as the file you
downloaded and run:

```sh
shasum -a 256 -c --ignore-missing SHA256SUMS.txt     # macOS
sha256sum -c --ignore-missing SHA256SUMS.txt         # Linux
```

On Windows, run `certutil -hashfile ScratchPad-X.Y.Z-windows-x64.msi SHA256` and
compare the result with the matching line in `SHA256SUMS.txt`. The file should be
reported as `OK` (or the hashes should be identical).

## Requirements

- JDK 21
- Nothing else: `./gradlew` downloads Gradle, Kotlin and Compose.

## Build, test, run

```sh
./gradlew test                 # unit tests + offscreen UI tests
./gradlew :desktopApp:run      # start the app
./gradlew :desktopApp:packageDistributionForCurrentOS   # dmg / msi / deb
```

On macOS the `run` task passes `-Xdock:name` and `-Xdock:icon` to the JVM (set in
`desktopApp/build.gradle.kts`), so the Dock shows "ScratchPad" and its icon instead of "java".

Packages land in `desktopApp/build/compose/binaries/main/` (`dmg`, `msi` or
`deb` for the OS you build on). Local packages are unsigned by default.

Set `SCRATCHPAD_HOME=/some/dir` to use a separate data folder (database and
attachments) instead of the platform default.

## Releasing

MASON owns the release train (`.mason/release.toml`): it cuts the build, pushes the
tag, dispatches the workflow on it, watches the run and owns the draft GitHub
release and its notes. The `Release` workflow (`.github/workflows/release.yml`)
runs only on a dispatch — MASON's dispatch on the tag it cut, or a hand-run dry
run on a branch. It runs the tests, builds the four installers (`package.yml`)
and attaches them to the draft; it never writes the draft's notes, and nothing
in it makes a build public — publication stays with the owner.

1. **Dry run.** On GitHub, open Actions → Release → **Run workflow**, pick the branch
   and enter a version such as `1.2.3`, with an optional build number such as `4`.
   `dry_run` defaults to true, so a run on a branch tests and packages the
   installers but creates no release; the installers are attached to the run as
   artifacts. Only a dispatch on a tag with `dry_run` turned off reaches the
   publish step.
2. **Tag and dispatch.** MASON pushes an annotated `vX.Y.Z-B` tag on a commit
   that is on `main`, then dispatches the workflow on that tag with the `version`
   and `build` inputs and `dry_run` off. A hand-pushed tag starts nothing: by
   hand it is Actions → Release → **Run workflow**, pick the tag, enter the same
   version and build and turn `dry_run` off. The run fails if the tagged commit
   is not on `main`, or if the tag does not match the `version` and `build`
   inputs.
3. **Wait** for the Release workflow to finish (Actions tab). MASON watches the
   run, confirms the five files below are on the draft and writes its notes.
4. **Check the draft.** Under Releases, open the draft for the tag. It should list
   `ScratchPad-1.2.3-macos-arm64.dmg`, `ScratchPad-1.2.3-macos-x64.dmg`,
   `ScratchPad-1.2.3-windows-x64.msi`, `ScratchPad-1.2.3-linux-x64.deb` and
   `SHA256SUMS.txt`. Download them and check them against `SHA256SUMS.txt`.
5. **Publish.** Press **Publish release**.

The tag sets the version: `v1.2.3-1` builds `1.2.3` build `1`, ignoring
`scratchpad.version` in `gradle.properties`. The version can be any
[semantic version](https://semver.org) (so `0.1.0`, `1.2.3` and `1.2.3-rc.1` are
accepted; `1.2`, `01.2.3` and `v1.2.3` are not), and the build is a positive integer
without leading zeros. Two limits sit outside this repository's check: MASON cuts only
plain `X.Y.Z` versions, and the Windows installer allows at most `255.255.65535`. The
version fields inside the installers hold the `X.Y.Z` part only. Every build of a
version gets its own tag, so a failed build costs a new tag instead of deleting and
re-pushing one; the installer names keep the version alone (`ScratchPad-1.2.3-*`), never
the build suffix. The dry run takes the same version in its `version` input, without
the `v`, plus the build in its optional `build` input.

If a run fails, read its log, fix the cause on `main` (or re-run the failed jobs if it
was a flake). While the release is still a draft, re-running the dispatch on the same
tag with `dry_run` off refreshes the draft's files. If the tag itself is wrong or the
fix needs a new commit, the tag cannot move: delete it (`git push origin
:refs/tags/v1.2.3-1` and `git tag -d v1.2.3-1`) and the draft, then have MASON cut a
new tag — or simply release the next build number. The workflow never modifies a
published release; to fix one, publish a new version.

## Data location

| OS      | Folder                                      |
|---------|---------------------------------------------|
| macOS   | `~/Library/Application Support/ScratchPad/` |
| Windows | `%APPDATA%\ScratchPad\`                     |
| Linux   | `$XDG_DATA_HOME/scratchpad/` (`~/.local/share/scratchpad/`) |

## Shortcuts

These work in every editing mode (native, emacs, vi) and never reach the mode:

| Action                | macOS     | Windows / Linux |
|-----------------------|-----------|-----------------|
| Back / forward        | Cmd-[ / Cmd-] | Alt-Left / Alt-Right |
| Search                | Cmd-F     | Ctrl-F (Ctrl-Shift-F in emacs/vi while editing) |
| New item              | Cmd-N     | Ctrl-N (Ctrl-Shift-N in emacs/vi while editing) |
| Copy the open item    | Cmd-Shift-C | Ctrl-Shift-C  |

## License

Copyright (C) 2026 Brian Martin

ScratchPad is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, either version 3 of the License, or (at your option) any later version.

ScratchPad is distributed in the hope that it will be useful, but WITHOUT ANY
WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR
A PARTICULAR PURPOSE. See the [GNU General Public License](LICENSE) for more
details.
