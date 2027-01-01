# 3082: Copy image attachments as images

Copy still puts the Markdown text on the clipboard. When the item has an image
attachment, that image is also offered as an image flavor (`DataFlavor.imageFlavor`
and `image/png`), so image-accepting targets paste the image and text-only
targets still get the text.

**Multiple images:** only the first image attachment (list order, i.e. by
attachment id) is put on the clipboard as an image, because a clipboard holds one
image. Every attachment still appears in the text — by name when it is the
clipboard image, with its full path otherwise, since
[4685](4685-copy-lists-paths-of-images-not-copied.md), which replaces this
part of the decision.

Images that Java cannot decode (HEIC, SVG) fall back to text only. The choice of
image is pure logic in `CopyFormatter.payload` (shared); the AWT Transferable is
thin glue in `desktopApp`.
