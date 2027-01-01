# 4687: Drag attachments out as a copy-only file list

Dragging an attachment icon out of the window offers its stored file to other
applications as a file list (`DataFlavor.javaFileListFlavor`). The owner
approved this on 2026-12-31.

**Copy is the only action.** The drag supports copy only, never move or link, so
a target can read or duplicate the file but can never move or alter the stored
original. The item keeps its attachment even if the target edits the dragged
copy.

**The stored name is kept.** The dragged file carries its stored name (such as
`12-screenshot.png`); ScratchPad makes no renamed copy. This matches how the file
is stored under `attachments/<item-id>/<attachment-id>-<name>`.

**A drag ending on the edit view adds nothing.** The edit view is itself a drop
target, so while an attachment drag is under way it neither highlights nor accepts
the drop; once the drag completes or is cancelled, drops from other apps attach as
usual. A missing stored file starts no drag.