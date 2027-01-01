# 4685: Copy lists the path of every image it leaves off the clipboard

This replaces the "Multiple images" part of
`docs/decisions/3082-copy-image-attachments.md` (owner-approved task,
2026-12-31). The stage note is `docs/stages/s4932.md`.

The clipboard keeps one image — the first image attachment (list order) when
it decodes, plus the text — so 3082 stands there. What changes is the text:
every attachment that is not the clipboard image is listed with its full
path, `- <file name> (<full path>)`, so an agent or a person on this Mac can
open the file the text names. The clipboard image keeps its name alone, so an
item with one decodable image copies exactly as before. Email, the share
sheet and "Save as Markdown…" keep names only (`CopyFormatter.format`): a
local path is no use to another person.

**Why.** Copying an item with two images silently lost the second: the text
listed every attachment by name, so it looked as if they all came along. On
2026-12-31 an item with two screenshots was pasted into a Claude session; the
first arrived, the second — the one the work depended on — did not, and the
task it was for stopped.

**What the copy does now** (`AppState.copyItem`, `CopyFormatter.copyText`):

- The text is built after `encodePng`, so an image Java cannot decode (HEIC,
  SVG) is listed with its path like any attachment that stayed off the
  clipboard; a non-image attachment always is.
- After a copy that left images behind, the app showed "Copied with 1 of 2
  images. The text has the path of the other." (`CopyNotice`, shown in the
  `App` snackbar); a copy with no image left behind showed nothing. This part
  is superseded by
  [4692](4692-copy-offers-every-attachment-as-a-file.md): every attachment goes
  on the clipboard as a file, so nothing is left behind and the notice, with
  `CopyNotice`, is gone.