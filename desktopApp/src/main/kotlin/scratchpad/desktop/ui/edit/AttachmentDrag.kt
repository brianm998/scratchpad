package scratchpad.desktop.ui.edit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.DragAndDropTransferable
import scratchpad.desktop.platform.FileListTransferable
import java.io.File

/**
 * Whether an attachment is being dragged out of the app right now. The edit view is
 * itself a drop target, so without this the view would treat its own drag ending on
 * it as a new drop and attach a duplicate of the file. Set when a drag starts and
 * cleared when that drag completes or is cancelled; while it is set, the drop target
 * neither highlights nor accepts the drop.
 */
object AttachmentDragState {
    var isDragging by mutableStateOf(false)
        private set

    fun begin() { isDragging = true }

    fun end() { isDragging = false }
}

/** The files an attachment drag offers: its stored [file], or nothing when that file is gone. */
fun attachmentDragFiles(file: File): List<File>? = if (file.exists()) listOf(file) else null

/**
 * The drag data for [file]: it offers the stored file as a file list with copy as the
 * only supported action, so a target can duplicate the file but can never move or
 * alter the stored original. Returns null when the file is missing, so that no drag is
 * started for an attachment whose stored copy is gone.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
fun attachmentTransferData(file: File): DragAndDropTransferData? {
    val files = attachmentDragFiles(file) ?: return null
    return DragAndDropTransferData(
        transferable = DragAndDropTransferable(FileListTransferable(files)),
        supportedActions = listOf(DragAndDropTransferAction.Copy),
        // AWT hands a null action when the drag is cancelled rather than dropped.
        onTransferCompleted = { _: DragAndDropTransferAction? -> AttachmentDragState.end() },
    )
}

/**
 * Makes this element a drag source for an attachment's stored [file], offering it to
 * other applications as a file list (copy only). Does nothing when the file is
 * missing, so a missing stored copy starts no drag.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
fun Modifier.attachmentDragSource(file: File): Modifier {
    val data = attachmentTransferData(file) ?: return this
    return this.dragAndDropSource {
        AttachmentDragState.begin()
        data
    }
}