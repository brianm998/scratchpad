# ScratchPad — Specification

## Problem

Ideas for projects show up long before they are ready to become a full
prompt, ticket or plan. Today they end up scattered across notes apps, chat
drafts, screenshots and downloads folders, with no link to the project they
belong to and no sense of which ones matter most. ScratchPad is one place to
drop a rough idea — text plus any files that go with it — file it under a
project, give it a priority, and come back to it later to refine, copy out or
mark done.

## Goals

- Capture an idea in seconds: pick (or create) a project, type a title, start
  writing.
- Keep everything about an idea together: title, body, status, priority,
  project, and attachments of any file type (images, video, PDF, text, …).
- Browse ideas across one or several projects at once, filtered by status
  and priority.
- Search every idea by title, body and attachment names from a search box
  that is always visible at the top of the left panel.
- Edit text comfortably with the keys the user already knows: platform native
  (default), emacs, or vi.
- Move around like a web browser: back and forward restore the exact screen,
  selection, scroll and cursor position.
- Get an idea out quickly: one-click Copy, Complete, and Share.
- Run on macOS, Linux and Windows from one Kotlin / Compose codebase, with a
  data layer that can later be reused by a mobile app.

## Non-goals

- No sync between machines, accounts, or cloud storage in these milestones.
- No collaboration or multi-user features.
- No live Markdown rendering or rich text; the body is plain text.
- No full emacs or vi emulation (no ex commands, macros, registers beyond
  one, elisp, plugins, splits). Only the common keystrokes for editing English
  text.
- No mobile app yet (the data layer is kept multiplatform-ready).
- No SMS or social-network sharing on desktop (not offered by Linux/Windows).
- No AI features.

## Approach (architecture, stack, components)

**Stack**

- Kotlin (latest stable 2.x) with Compose Multiplatform for Desktop (JVM),
  built with Gradle through the Gradle wrapper (`./gradlew`), JDK 21.
- SQLite via SQLDelight (the SQLite JDBC driver on desktop; SQLDelight also
  has Android and iOS drivers, which keeps the mobile path open).
- Kotlin coroutines + Flow for reactive queries.
- Tests: `kotlin.test`/JUnit for logic; Compose Desktop UI tests
  (`runComposeUiTest`) which render **offscreen** — no window is ever opened
  on the screen during automated runs.
- Packaging (later milestone): Compose Desktop `nativeDistributions`
  (dmg / msi / deb).

**Modules**

- `shared` — Kotlin Multiplatform module (JVM target now): domain model,
  SQLDelight schema and queries, repositories, attachment store, copy-text
  formatter, navigation history, editing keymaps (pure logic, no UI).
- `desktopApp` — Compose Desktop UI, drag-and-drop, clipboard, share,
  settings, `main()`.

**Data (SQLite, one file)**

- `project(id, name UNIQUE, created_at)`
- `status(id, name UNIQUE, built_in, sort_order)` — seeded with
  `initial`, `filed`, `done` (built-in, cannot be deleted or renamed); the
  user may add, rename and delete their own.
- `item(id, project_id, status_id, priority, title, body, created_at,
  updated_at)` — `priority` is one of `LOW`, `NORMAL` (default), `HIGH`,
  `URGENT`.
- `attachment(id, item_id, original_name, stored_path, mime_type,
  size_bytes, added_at)`
- `item_fts` — SQLite FTS5 index over item title, body and the item's
  attachment file names, kept current by triggers.
- `nav_state(...)` — the back/forward stack and current position, persisted.
- `setting(key, value)` — editing mode etc.
- Schema migrations via SQLDelight `.sqm` files from version 1.

**Data location**

- macOS: `~/Library/Application Support/ScratchPad/`
- Windows: `%APPDATA%\ScratchPad\`
- Linux: `$XDG_DATA_HOME/scratchpad/` (default `~/.local/share/scratchpad/`)
- Overridable with the `SCRATCHPAD_HOME` environment variable (used by tests).
- Contains `scratchpad.db` and `attachments/<item-id>/<attachment-id>-<name>`.

**Attachments**

- Dropping files anywhere on the item edit view copies each file into the
  attachments folder and records it. The original is never modified.
- Each attachment shows as a small icon (by type: image, video, PDF, text,
  audio, archive, generic) in the top-right corner, beside the title, with
  the file name as a tooltip. Images show a thumbnail.
- Double-click opens it with the system default app. Right-click shows a
  menu with "Open", "Copy", "Move to note…" and "Delete". "Copy" puts that
  one stored file on the clipboard as a file list, and an image Java can
  decode also as the image flavors, with no text; it is the fallback for apps
  that paste several files badly, and the item's own Copy button still copies
  the whole item. If the stored file is gone the clipboard is left alone.
  "Move to note…" picks another item and moves the record and the copied file
  to it. Delete asks for confirmation, then removes the record and the copied
  file.
- Dragging an attachment icon out of the window offers its stored file to
  other applications as a file list, with copy as the only action, so the
  stored original is never moved or altered. A drag that ends back on the
  edit view adds nothing; if the stored file is gone, no drag starts.
- Deleting an item deletes its attachments.

**Screens**

- *Top bar*: `<` and `>` (back/forward) at top-left, then the filter panel:
  status (multi-select; `done` unchecked by default) and priority
  (multi-select). A settings (gear) button at top-right.
- *Left pane, search box*: fixed at the top of the left pane, above the
  project list, so it never scrolls away. Focus it with Cmd-F (Ctrl-F or Ctrl-Shift-F on Windows/Linux).
  Typing (debounced ~250 ms) searches all projects. It matches words and
  word prefixes in the item title, the body, and the attachment file names,
  case-insensitively. The search can be scoped with chips under the box: "Everything" (default), "Title", "Body",
  "Attachments". A "Has attachments" toggle limits results to items that
  have at least one attachment. Esc or the ✕ clears the search and
  returns to the previous screen.
- *Main pane — search results*: replaces the list while a search is
  active. Results are grouped by project and ordered by relevance (FTS
  rank), then priority. Each row shows the title with the matching words
  highlighted, a one-line snippet of the body around the match, and the
  names of any attachments that matched. Rows have the same Copy and
  Complete buttons as the list. The status and priority filters in the top
  bar still apply (so `done` items appear only when `done` is selected).
  Clicking a result opens the edit view; `<` returns to the results.
- *Left pane, project list*: a scrollable project list under the search
  box, with item counts and a "+" button on each row for a new item in that
  project. Click selects one;
  Cmd/Ctrl-click and Shift-click select several. A "+ New project" row at the
  top opens an inline name field (Enter to create).
- *Main pane — list view*: items of the selected projects, grouped under a
  header per project, sorted by priority (Urgent first) then last edited.
  Each row shows priority colour, title, status, attachment count, and the
  Copy and Complete buttons. A "+ New item" button per project group (and
  Cmd/Ctrl-N for the first selected project). Right-clicking an item shows a
  "Delete" entry, which asks for confirmation and then removes the item and
  its attachments.
- *Main pane — edit view* (replaces the list when an item is selected):
  a row at the top with project picker (including "New project…"), status
  picker (including "New status…"), priority picker, and Copy / Complete /
  Share buttons; then the editable title with attachment icons at its right;
  the title is focused when the item opens (unless a saved focus is
  restored on back/forward);
  body below filling the rest. Changes autosave (debounced ~500 ms and on
  leaving the view).
- *Settings view*: editing mode (Platform native / Emacs / Vi), Font family
  (a dropdown: "Default (monospace)", then installed monospace families, then
  all other installed families) and Font size (a number field plus − / + and
  Reset buttons, 8-48, with a live preview line), manage statuses (add,
  rename, delete user statuses), show data folder.

**Buttons**

- *Copy* (standard two-overlapping-sheets icon): puts on the clipboard:
  `# <title>`, blank line, body, then — if there are attachments — a blank
  line and `Attachments:` followed by `- <file name>` per attachment; an
  attachment that is not the one image on the clipboard is listed with its
  full path, `- <file name> (<full path>)` (4685). With two or more
  attachments and at least one image, the stored files are offered too, as a
  file list in attachment order, after the text, image and PNG flavors (4692);
  a stored file that is gone is left out. The icon turns into a check mark
  with "Copied" for ~1.5 s.
- *Complete* (check-circle icon): sets status to `done`; the item leaves the
  list unless `done` is selected in the filter. In edit view, an "Undo"
  snackbar appears for a few seconds.
- *Share* (platform share icon), Milestone 3: menu with "Email…" (opens the
  default mail client via `mailto:` with subject = title, body = copy text)
  and "Save as Markdown…" (file dialog). On macOS, a native share menu
  (`NSSharingServicePicker`) is added in a later step of that milestone.

**Navigation history**

- Every screen change (project selection, opening an item, opening settings,
  filter change, running a search) pushes an entry: screen kind, selected
  project ids, item id, filters, search query and scopes, scroll offset, and for edit view the focused field and cursor
  position. Before leaving a screen its current scroll/cursor is saved into
  its entry.
- `<` / `>` buttons, plus Alt+Left / Alt+Right (Windows/Linux) and
  Cmd+[ / Cmd+] (macOS). Going back then navigating somewhere new drops the
  forward entries, as in a browser. Entries pointing at deleted items or
  projects are skipped.
- The stack (capped at 200 entries) and position persist in SQLite, so the
  app reopens where it was left.

**Font shortcuts**

- Cmd - / Cmd + (macOS) and Ctrl - / Ctrl + (Windows/Linux) make the font
  smaller / bigger by 1 (`=` and the numpad keys also work); Cmd-0 / Ctrl-0
  resets to the default size. They work in all three editing modes.

**Editing modes** (apply to both the title and body fields)

Implemented as a keymap layer in front of Compose text fields: a pure
`KeyHandler` in `shared` takes (mode state, key event, text + selection) and
returns (new text + selection, new mode state, consumed?). This keeps every
keystroke unit-testable without UI. Shortcuts the app itself owns (Copy
button shortcut, navigation, Cmd shortcuts on macOS) keep working in all
modes; in emacs/vi mode, Ctrl-keys inside a text field go to the mode. On
Windows/Linux that includes Ctrl-N and Ctrl-F there (new item and search stay
available as Ctrl-Shift-N and Ctrl-Shift-F in every mode; plain Ctrl-N / Ctrl-F
still work as app shortcuts in native mode and outside a text field).

- *Platform native* (default): standard Compose text field behaviour
  (Cmd on macOS, Ctrl on Windows/Linux; Option/Ctrl word movement).
- *Emacs* (Meta = Option on macOS, Alt elsewhere):
  `C-f C-b C-n C-p` char/line moves; `M-f M-b` word moves (also `M-Left/Right`),
  where a word is anything between white space, so "foo-bar" is one;
  `C-Left/Right` and the word commands below stop at punctuation (an
  apostrophe inside a word, as in "don't", does not split it); `C-M-f C-M-b` balanced expression moves; `M-{ M-}` paragraph
  back/forward; `M-a M-e` sentence start/end; `C-a C-e` line
  start/end; `M-m` first non-blank of the line; `M-< M->` and `C-Home/End`
  start/end of field; `C-v M-v` page down/up; `C-u` and `M-<digit>` give a
  count to the next key (`C-u` alone is 4, `C-u C-u` is 16, `M--` negates);
  while the mark is set, plain arrows, Home and End move like
  `C-b C-f C-p C-n C-a C-e` and extend the region; `C-d` delete char, `M-d` kill
  word, `M-Backspace` kill word back, `C-k` kill to end of line (consecutive
  kills append); `C-space` set mark (the region from mark to cursor is highlighted and the caret stays visible), `C-g`
  cancel mark; `C-w` kill region, `M-w` copy region, `C-y` yank; `C-/` and
  `C-_` undo; `C-t` transpose chars; `M-u M-l M-c` upcase/downcase/capitalize
  word. `M-y` after a yank cycles through earlier kills (last 10). `C-x C-x`
  swaps point and mark, `C-x h` selects all, `C-x u` undoes, `C-o` opens a
  line, `C-j` inserts a newline, `M-t` transposes words, `M-@` marks the next
  word, `M-h` marks the paragraph, `M-z` + char kills through that char.
  Kill and yank use the system clipboard so text moves between ScratchPad and
  other apps.
  Incremental search inside the focused field (only that one field, unlike the
  search box, Cmd-F, which searches all items): `C-s` / `C-r` search forward /
  backward as you type, and again for the next / previous match. After a
  failed search the same key wraps around. `C-s C-s` repeats the last search.
  The prompt under the field reads `I-search:`, `Failing I-search:` or
  `Wrapped I-search:` (with `backward` for `C-r`), the part of the string that
  does not match is shown in red, and the current match and the other matches
  are highlighted. Case is ignored unless the string has an upper-case letter,
  and `M-c` switches case sensitivity; a space matches exactly one space.
  During a search: Backspace undoes the last step; Enter stops at the match;
  `C-g` first drops the failing part, then returns to where the search began;
  Esc ends it; any other command key ends it and then runs as usual, and so
  does a mouse click or the field losing focus. `C-w` adds the next word from
  the text and `C-y` the clipboard; `M-p` / `M-n` step through earlier
  searches, which all notes share until the app quits. After a search,
  `C-x C-x` returns to where it began. Not included: regexp search and
  query-replace.
- *Vi*: Normal, Insert and Visual (char and line) modes, with a small mode
  indicator (`-- NORMAL --` / `-- INSERT --` / `-- VISUAL --`) under the
  field. Existing items open in Normal mode, new items in Insert mode.
  Motions with counts: `h j k l w b e W B E 0 ^ $ gg G`, `f F t T` + char,
  `;` `,`. Insert: `i a I A o O`, `Esc` (and `Ctrl-[`) back to Normal.
  Operators with motions: `d c y` (e.g. `dw`, `c$`, `y3w`), doubled for
  lines (`dd cc yy`), `D C`, `x X`, `r` + char, `J`, `~`. Paste `p P`. Undo
  `u`, redo `Ctrl-r`, repeat `.` for the last change. Visual `v`/`V` with
  motions, then `d y c x >` etc. Yank and delete go to the system clipboard.
  `/` search is not included. In the single-line title, `j`/`k` move focus
  to the body / stay; in the body, `k` on the first line moves to the title.

## Decisions

- **Deleting an item** → Permanent: a confirmation dialog, no undo. Offered
  only from the list view's right-click menu, not from search results or the
  edit view.
- **Platforms** → Desktop first: macOS, Linux, Windows. Mobile maybe later.
- **Stack** → Kotlin + Compose Multiplatform Desktop, Gradle wrapper, JDK 21,
  SQLite via SQLDelight (owner chose Compose/Kotlin; SQLDelight chosen
  because it also works on Android/iOS later).
- **Attachments: copy or link?** → Copy each dropped file into ScratchPad's
  data folder, so the item keeps it even if the original moves.
- **Is "done" a status?** → Yes. Built-in statuses `initial`, `filed`,
  `done`; the user may add more. `done` items are hidden unless `done` is
  selected in the filters.
- **Priority scale** → Four fixed levels: Low, Normal (default), High,
  Urgent, each with a colour.
- **Share on desktop** → Email (mailto) and Save as Markdown on all
  platforms; native macOS share menu later. No SMS/social on desktop.
- **What Copy puts on the clipboard** → Title as a Markdown heading, blank
  line, body, then a list of attachment file names, each with its full path
  unless it is the image on the clipboard (4685). An item with two or more
  attachments, at least one an image, also offers every stored file as a file
  list (4692, replacing part of 3082). Button shows a check mark and
  "Copied" for ~1.5 s.
- **Body formatting** → Plain text (Markdown typed by hand), no rendering.
- **Multiple projects selected** → Items grouped by project; within a
  group, sorted by priority then last edited. Filters in the top bar:
  status and priority.
- **Search** (added by the owner) → A search box fixed at the top of the
  left pane, above the scrolling project list. It searches title, body and
  attachment file names across all projects, with a "Has attachments"
  toggle. Results show in the main view, grouped by project. It uses an
  SQLite FTS5 index. It does not search inside attachment contents (such as
  PDF text); that could come later.
- **History across restarts** → Yes, the back/forward stack and positions
  persist in SQLite.
- **Milestone split** → M1: core app with platform-native editing;
  M2: emacs/vi modes + settings; M3: Share + packaging.
- **Default editing mode** → Platform native.
- **Repository** → GitHub, public, `brianm998/scratchpad`, base branch `main`.
- **Font** → The platform monospace by default (Menlo on macOS, Consolas on
  Windows, DejaVu Sans Mono on Linux, else the generic monospace family); one
  family for the whole app; size 8-48, default 14, scaled through the
  density font scale. The choice persists in settings.
- **Automated UI tests** → Offscreen Compose UI tests only; nothing is
  shown on the Mac's screen during automated runs.
- **Releases** → Made by a `vX.Y.Z-B` tag (`v{version}-{build}`) on a commit
  on `main` plus MASON's dispatch of the Release workflow on that tag (the
  trigger change is the owner's, 2027-01-01; a hand-pushed tag starts
  nothing). The tag form is the owner's choice, 2026-12-31: "two builds of one
  version never share a tag", so a second build of `1.0.0` is `v1.0.0-2`.
  MASON cuts the build, pushes the tag, dispatches the workflow on it and owns
  the draft GitHub release and its notes; the workflow only attaches the
  files, and the owner publishes the draft.
  Packages: macOS arm64 and x64 dmg, Windows x64 msi, Linux x64 deb.
  (Decisions 4659, 4671, 4673 and 4752.)

## Open questions

None.

## Milestones

### Milestone 1 — Core ScratchPad (platform-native editing)

Projects, items, statuses, priorities, filters, attachments, Copy, Complete,
and back/forward navigation, with standard text editing.

Acceptance criteria:

- `./gradlew test` passes on macOS (x86_64 and Apple Silicon); `./gradlew
  :desktopApp:run` opens the ScratchPad window.
- On first launch the database is created in the platform data folder (or
  `SCRATCHPAD_HOME`) with statuses `initial`, `filed`, `done`.
- The user can create a project from the left pane in one step (type a name,
  press Enter) and from the edit view's project picker ("New project…").
- Selecting one project shows its items; Cmd/Ctrl- or Shift-click selects
  several and the list shows items grouped under each project.
- A new item can be created, with title and body editable; changes persist
  after quitting and relaunching.
- Each item has a project, a status (default `initial`), and a priority
  (default Normal) that can be changed in the edit view; the user can add a
  new status.
- Filters at the top narrow the list by status and priority; `done` items
  are hidden by default and shown when `done` is selected.
- A search box sits at the top of the left pane and stays in place when the
  project list scrolls. Typing a word finds items in any project whose
  title, body or attachment file names contain it. Results appear in the
  main view grouped by project, with matches highlighted. The Title / Body /
  Attachments scope and the "Has attachments" toggle narrow the results.
  Clearing the search returns to the previous screen. A search can be
  revisited with `<` / `>`.
- Dropping one or more files of any type onto the edit view copies them
  into the data folder and shows an icon per file at the top right; right-
  click → Delete removes it (record and copy); double-click opens it.
- The Copy button, in list and edit view, puts the specified text on the
  clipboard and shows "Copied" feedback.
- The Complete button sets the item to `done` and removes it from the
  default list view.
- `<` and `>` move back and forward through visited screens, restoring
  selected projects, filters, scroll position, and the open item with its
  cursor position; the history survives a restart.
- Unit tests cover the repositories, copy formatter, attachment store and
  navigation history and search (title, body and attachment-name matches,
  scopes, has-attachments, status filter); at least one offscreen UI test
  drives create item → edit → copy, and one drives search → open result →
  back.

### Milestone 2 — Editing modes and settings

Acceptance criteria:

- A settings view (gear button) lets the user choose Platform native
  (default), Emacs or Vi; the choice persists and applies immediately to the
  title and body fields.
- Settings also lets the user add, rename and delete their own statuses
  (built-in ones are protected; deleting a status in use asks which status to
  move its items to).
- Every emacs keystroke listed in the Approach works as described, each
  covered by a `KeyHandler` unit test.
- Every vi keystroke listed in the Approach works as described, including
  counts, operator + motion, visual mode, undo/redo and `.`, each covered by a
  `KeyHandler` unit test; the mode indicator shows the current vi mode.
- App shortcuts (navigation, Copy) still work in all three modes.
- Settings has a Font family choice (default platform monospace) and a Font
  size control (8-48, default 14); both persist and apply immediately to the
  whole app.
- Cmd -/+ (macOS) or Ctrl -/+ (Windows/Linux) change the font size and
  Cmd/Ctrl-0 resets it, in all three editing modes.

### Milestone 3 — Share and packaging

Acceptance criteria:

- The Share button in list and edit view offers "Email…" (opens the default
  mail client with subject and body filled in) and "Save as Markdown…".
- On macOS, Share also offers the native share menu (Mail, Messages,
  AirDrop, Notes, …) with the item's text and attachments.
- `./gradlew :desktopApp:packageDistributionForCurrentOS` produces an
  installable app for the current OS (dmg on macOS); CI builds and tests on
  macOS, Linux and Windows.

## Acceptance criteria

The project is done for this specification when all three milestones'
acceptance criteria hold, `./gradlew test` passes in CI on macOS, Linux and
Windows, and no automated test opens a window on the screen.

## How to try it

To try Milestone 1, on the iMac or on marmot:

1. `cd /Users/brian/git/scratchpad` (or a fresh clone of
   `brianm998/scratchpad`).
2. `./gradlew test` — expect `BUILD SUCCESSFUL`.
3. `./gradlew :desktopApp:run` — the ScratchPad window opens.
4. Create a project with "+ New project", then "+ New item"; type a title
   and a body.
5. Drag an image and a PDF onto the item; their icons appear top right.
   Right-click one → Delete.
6. Press Copy and paste into a text editor; check the format.
7. Create a second project with an item; Cmd-click both projects and see
   both groups.
8. Press Complete on an item; it disappears; tick `done` in the filters and
   it is back.
9. Type a word from one item's body into the search box at the top left;
   the results show in the main view. Search for the PDF's file name, and
   try the "Has attachments" toggle. Open a result, then press `<` to get
   back to the results.
10. Use `<` and `>` to move between the screens you visited; quit and
   relaunch and check you are back where you left off.

To use a throwaway database, run with `SCRATCHPAD_HOME=/tmp/scratchpad-try
./gradlew :desktopApp:run`.
