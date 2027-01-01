# 3082: Copy image attachments as images

Copy still puts the Markdown text on the clipboard. When the item has an image
attachment, that image is also offered as an image flavor (`DataFlavor.imageFlavor`
and `image/png`), so image-accepting targets paste the image and text-only
targets still get the text.

**Multiple images:** replaced by
[4692](4692-copy-offers-every-attachment-as-a-file.md), which replaces this
part of the decision (as [4685](4685-copy-lists-paths-of-images-not-copied.md)
did before it): the first image attachment (list order) is still the one put on
the clipboard as an image, because an image flavor holds one image, but an item
with two or more attachments and at least one image also offers every stored
file as a file list. Every attachment still appears in the text — by name when
it is the clipboard image, with its full path otherwise, since 4685.

Images that Java cannot decode (HEIC, SVG) fall back to text (and, since 4692,
to the file list when the item has several attachments). The choice of image is
pure logic in `CopyFormatter.clipboardImage` and `CopyPayload.files` (shared);
the AWT Transferable is thin glue in `desktopApp`.
