# ScratchPad

A desktop app for capturing project ideas before they become a full prompt:
a title, a body, any attachments you drop in, a status, a priority and the
project it belongs to — all kept in a local SQLite database.

Built with Kotlin and Compose Multiplatform for macOS, Linux and Windows.

See [STARTUP.md](STARTUP.md) for the full specification and milestones.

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
`deb` for the OS you build on). They are unsigned.

Set `SCRATCHPAD_HOME=/some/dir` to use a separate data folder (database and
attachments) instead of the platform default.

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
