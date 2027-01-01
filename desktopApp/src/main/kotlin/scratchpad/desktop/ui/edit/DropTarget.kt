package scratchpad.desktop.ui.edit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.graphics.Color
import java.io.File
import java.net.URI

/** Converts dropped `file:` URIs to paths, skipping anything else. */
fun dropUrisToPaths(uris: List<String>): List<String> = uris.mapNotNull {
    try { File(URI(it)).path } catch (_: Exception) { null }
}

/** Test seam: the function `onDrop` calls with the dropped paths. */
val DropFilesKey = SemanticsPropertyKey<(List<String>) -> Boolean>("DropFiles")
var SemanticsPropertyReceiver.dropFiles by DropFilesKey

/** Makes the element a drop target for files; [onFiles] receives their paths. Highlights while dragging over. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun Modifier.fileDropTarget(onFiles: (List<String>) -> Unit): Modifier {
    var hovering by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(onFiles)
    val deliver: (List<String>) -> Boolean = remember {
        { paths ->
            // Ignore a drop while an attachment is being dragged out, so the edit view
            // does not attach a duplicate of the file it is dragging.
            if (paths.isEmpty() || AttachmentDragState.isDragging) false else { current(paths); true }
        }
    }
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { hovering = true }
            override fun onExited(event: DragAndDropEvent) { hovering = false }
            override fun onEnded(event: DragAndDropEvent) { hovering = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                hovering = false
                val data = event.dragData() as? DragData.FilesList ?: return false
                val paths = dropUrisToPaths(data.readFiles())
                return deliver(paths)
            }
        }
    }
    return this
        .semantics { dropFiles = deliver }
        .background(if (hovering && !AttachmentDragState.isDragging) Color(0x2237A0FF) else Color.Transparent)
        .dragAndDropTarget(
            shouldStartDragAndDrop = { it.dragData() is DragData.FilesList && !AttachmentDragState.isDragging },
            target = target,
        )
}
