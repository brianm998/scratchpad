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
import scratchpad.shared.nav.NavStateRepository
import scratchpad.desktop.platform.DesktopFileOpener
import scratchpad.shared.search.SearchRepository
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.SettingsRepository

fun main() = application {
    val state = remember {
        val dir = DataDirectory().ensureCreated()
        val db = DatabaseFactory.open(dir)
        val store = AttachmentStore(dir, db)
        AppState(
            ProjectRepository(db), StatusRepository(db), ItemRepository(db, attachmentFiles = store), AwtClipboardService(),
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
            nativeShare = NativeSharePicker.forCurrentOs(),
            attachmentPaths = { id -> store.listForItem(id).map { store.fileFor(it).absolutePath } },
            attachments = store, fileOpener = DesktopFileOpener(),
            navRepo = NavStateRepository(db), searchRepo = SearchRepository(db),
            settingsRepo = SettingsRepository(db), dataDir = dir,
        )
    }
    Window(onCloseRequest = { state.flushEdits(); exitApplication() }, title = AppInfo.name) {
        App(state)
    }
}
