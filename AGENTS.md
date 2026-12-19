# Notes for agents working on ScratchPad

- Read `STARTUP.md` first: it is the specification, with decisions and
  milestones. Do not change a recorded decision without the owner.
- Stack: Kotlin, Compose Multiplatform Desktop, SQLDelight (SQLite), Gradle
  wrapper, JDK 21.
- Modules: `shared` (multiplatform logic: model, database, repositories,
  attachment store, copy formatter, navigation history, editing keymaps) and
  `desktopApp` (Compose UI and platform glue). Keep logic out of the UI so it
  can be unit-tested and reused on mobile later.
- Put new desktop UI state and its actions in a new file of its own (a small
  state holder that `AppState` holds), and add at most the one line that wires
  it into `AppState.kt` or `Main.kt`; do not grow those two files, which every
  desktop task edits.
- Build and test: `./gradlew test`. Run: `./gradlew :desktopApp:run`.
- UI tests must render offscreen (`runComposeUiTest`). Never open a window,
  take screenshots of the real screen, or run anything that shows on the
  screen in automated runs.
- Tests that touch the database or attachments set `SCRATCHPAD_HOME` (or
  inject a data directory) to a temporary folder; never use the real data
  folder.
- Editing modes (emacs, vi) are implemented as a pure `KeyHandler` in
  `shared`; add a unit test for every keystroke you add or change.
- Schema changes go in a new SQLDelight migration (`.sqm`), never by editing
  an applied one.
- Keep pull requests to one task; update STARTUP.md only when the owner
  agrees to a change.

## Filing work for the pipeline

If you file a task that already contains the plan (the files to change, the
approach and the acceptance criteria), mark it explored so the pipeline skips
its exploring step: pass `explored: true` to `file_proposal`, or `--explored` to
`mason task add`, or put `explored: true` in the task's front matter. Only do
this when the task body really is the plan. Run `mason help filing` for details.
