# 4696: an attachment's "Copy" offers that one file and no text

The stage note is `docs/stages/s4943.md`. Approved by the owner on
2026-12-31 as a fallback for apps that handle a paste of several files badly,
next to the item Copy that 3082, 4685 and 4692 settled.

Right-clicking an attachment shows "Open", "Copy", "Move to note…" and
"Delete". "Copy" puts **only that attachment's stored file** on the
clipboard:

- the file, as a file list (`DataFlavor.javaFileListFlavor`) of one entry,
  after the image flavors when there is an image;
- the image flavors (`DataFlavor.imageFlavor` and the PNG flavor) too, when
  the attachment is an image Java can decode;
- **no text flavor at all**. The item's Copy is the copy that carries the
  Markdown text; this one is the file.

A stored file that no longer exists leaves the clipboard as it was. Files
carry their stored names (`<attachment-id>-<name>`, e.g.
`12-screenshot.png`), as 4692 does; that is accepted.

**Why no text.** A target that pastes a file list badly is the whole reason
for this entry, and such an app would rather have the file than a heading and
a body describing it. Offering an empty text would only add a flavor to
ignore.

**Why the item's Copy is unchanged.** It copies the item — text, the first
image, and since 4692 every attachment as a file list — and stays the way an
item is shared. This entry is per attachment, and the two never feed each
other.

**Kind, not decoding, decides the image flavors.** An attachment recorded as
an image is decoded and offered as an image when that works; anything else is
not read at all, so clicking "Copy" on a video never decodes its bytes. An
image Java cannot read (HEIC, SVG) copies as the file alone.