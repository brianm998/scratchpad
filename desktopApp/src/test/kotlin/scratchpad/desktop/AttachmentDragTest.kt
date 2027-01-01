package scratchpad.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.runComposeUiTest
import scratchpad.desktop.ui.edit.AttachmentDragState
import scratchpad.desktop.ui.edit.DropFilesKey
import scratchpad.desktop.ui.edit.attachmentDragFiles
import scratchpad.desktop.ui.edit.attachmentTransferData
import scratchpad.desktop.ui.edit.fileDropTarget
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
class AttachmentDragTest {
    private val dropNode = SemanticsMatcher.keyIsDefined(DropFilesKey)

    private fun androidx.compose.ui.test.ComposeUiTest.drop(paths: List<String>) {
        val deliver = onNode(dropNode).fetchSemanticsNode().config[DropFilesKey]
        runOnIdle { deliver(paths) }
        waitForIdle()
    }

    private fun tempFile(name: String): File =
        File(Files.createTempDirectory("attach-drag").toFile(), name).apply { writeText("x") }

    @Test
    fun dragOffersExactlyTheStoredFile() {
        val file = tempFile("12-screenshot.png")
        assertEquals(listOf(file), attachmentDragFiles(file))
    }

    @Test
    fun missingStoredFileStartsNoDrag() {
        val missing = File(Files.createTempDirectory("attach-drag").toFile(), "gone.png")
        assertNull(attachmentDragFiles(missing))
        assertNull(attachmentTransferData(missing))
    }

    @Test
    fun existingStoredFileBuildsDragData() {
        assertNotNull(attachmentTransferData(tempFile("12-screenshot.png")))
        assertNotNull(attachmentTransferData(tempFile("clip.mp4")))
    }

    @Test
    fun copyIsTheOnlySupportedAction() {
        val data = assertNotNull(attachmentTransferData(tempFile("clip.mp4")))
        val actions = data.supportedActions.toList()
        assertEquals(1, actions.size)
        assertTrue(DragAndDropTransferAction.Copy in actions)
        assertTrue(DragAndDropTransferAction.Move !in actions)
        assertTrue(DragAndDropTransferAction.Link !in actions)
    }

    @Test
    fun dropTargetIgnoresTheDropWhileDraggingAndAcceptsAgainAfter() = runComposeUiTest {
        val calls = mutableListOf<String>()
        setContent {
            Box(Modifier.fillMaxSize().fileDropTarget { calls += it.single() }) { Text("x") }
        }
        waitForIdle()
        try {
            // An attachment drag is under way: a drop landing on the edit view is ignored.
            AttachmentDragState.begin()
            drop(listOf("/tmp/a.png"))
            assertEquals(emptyList<String>(), calls)
        } finally {
            AttachmentDragState.end()
        }
        // The drag completed or was cancelled: drops from other apps attach again.
        drop(listOf("/tmp/b.txt"))
        assertEquals(listOf("/tmp/b.txt"), calls)
    }
}