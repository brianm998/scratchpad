package scratchpad.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import scratchpad.desktop.platform.NativeSharePicker
import scratchpad.shared.AppInfo
import scratchpad.shared.attach.AttachmentStore
import scratchpad.shared.data.DataDirectory
import scratchpad.shared.data.DatabaseFactory
import scratchpad.desktop.platform.AwtClipboardService
import scratchpad.desktop.platform.DesktopFileOpener
import scratchpad.shared.attach.AttachmentStore
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository

fun main() = application {
    val state = remember {
        val dataDir = DataDirectory().ensureCreated()
        val db = DatabaseFactory.open(dataDir)
        val store = AttachmentStore(dataDir, db)
        AppState(
            ProjectRepository(db), StatusRepository(db), ItemRepository(db), AwtClipboardService(),
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
            nativeShare = NativeSharePicker.forCurrentOs(),
            attachmentPaths = { id -> store.listForItem(id).map { store.fileFor(it).absolutePath } },
            attachments = store, fileOpener = DesktopFileOpener(),
        )
    }
    Window(onCloseRequest = { state.flushEdits(); exitApplication() }, title = AppInfo.name) {
        App(state)
    }
}
