# 4692: Copy offers every attachment as a file when an item has several

This replaces the "Multiple images" part of
`docs/decisions/3082-copy-image-attachments.md`, which
`docs/decisions/4685-copy-lists-paths-of-images-not-copied.md` had already
amended (owner-approved task, 2026-12-31). The stage note is
`docs/stages/s4939.md`.

Copying an item with several images now brings all of them. The clipboard
keeps the text and, when the item has an image, the first image as an image
flavor (3082 stands there), and — when the item has **two or more attachments
and at least one of them is an image** — every attachment's stored file as a
file list (`DataFlavor.javaFileListFlavor`), in attachment order, after the
text, image and PNG flavors. A private macOS pasteboard test on 2026-12-31 set
text, PNG data and a two-entry `NSFilenamesPboardType` list together; AppKit
read back the text, the PNG and both file URLs.

**Why.** 4685 stopped a copy from silently losing the second image by putting
its path in the text, which is still right and stays: a terminal takes only
the text. But a path is for a person or an agent that can open a file, and it
lost the second image for every target that pastes what the clipboard offers.

**What the copy does now** (`CopyPayload.files`, `AppState.copyItem`,
`ItemTransferable`):

- The rule is pure and in `shared`: `CopyPayload.files(attachments)` returns
  every attachment in list order when there are two or more and at least one
  is an image, and nothing otherwise. One attachment, or several with no image
  among them, copy exactly the flavors they did before this task.
- The file list does not depend on decoding, so an image Java cannot read
  (HEIC, SVG) still brings the others along; only the image flavor is missing.
- A stored file that no longer exists is left out; the copy does not fail.
- Files carry their stored names (`<attachment-id>-<name>`, e.g.
  `12-screenshot.png`). That is accepted.
- The text is unchanged from 4685: the clipboard image keeps its name alone,
  every other attachment is listed `- <file name> (<full path>)`.
- There is no longer a message that some images were left behind: `CopyNotice`
  and the snackbar it fed are gone, so no UI text says images stayed off.