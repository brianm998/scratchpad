package scratchpad.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import scratchpad.desktop.platform.AwtSaveDialog
import scratchpad.desktop.platform.ClipboardService
import scratchpad.desktop.platform.FileOpener
import scratchpad.desktop.platform.NoOpFileOpener
import scratchpad.shared.attach.Attachment
import scratchpad.shared.attach.AttachmentStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import java.io.File
import scratchpad.desktop.platform.DesktopMailLauncher
import scratchpad.desktop.platform.MailLauncher
import scratchpad.desktop.platform.NativeSharePicker
import scratchpad.desktop.platform.ShareAnchor
import scratchpad.desktop.platform.SaveDialog
import scratchpad.shared.share.ShareFormatter
import scratchpad.shared.copy.CopyFormatter
import scratchpad.shared.model.ItemFilter
import scratchpad.shared.model.ProjectItems as ProjectItemsGroup
import scratchpad.shared.repo.ItemRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import scratchpad.shared.model.Priority
import scratchpad.shared.model.ProjectSelection
import scratchpad.shared.model.ProjectSummary
import scratchpad.shared.model.RepositoryException
import scratchpad.shared.model.Status
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.desktop.ui.edit.EditItemState

sealed interface Screen {
    /** Grouped item list of the selected projects. */
    data object ProjectItems : Screen

    /** Edit view of one item. */
    data class ItemEdit(val itemId: Long) : Screen
}

/** UI-independent application state; all mutation goes through its methods. */
class AppState(
    private val projectRepo: ProjectRepository,
    private val statusRepo: StatusRepository,
    private val itemRepo: ItemRepository,
    private val clipboard: ClipboardService,
    private val scope: CoroutineScope,
    private val mailLauncher: MailLauncher = DesktopMailLauncher(),
    private val saveDialog: SaveDialog = AwtSaveDialog(),
    /** The native share sheet, or null where the platform has none (hides "More…"). */
    val nativeShare: NativeSharePicker? = null,
    /** Absolute paths of the stored attachment files of an item. */
    private val attachmentPaths: (Long) -> List<String> = { emptyList() },
    private val attachments: AttachmentStore? = null,
    private val fileOpener: FileOpener = NoOpFileOpener,
) {
    private val _projects = MutableStateFlow(projectRepo.list())
    val projects: StateFlow<List<ProjectSummary>> = _projects.asStateFlow()

    private val _statuses = MutableStateFlow(statusRepo.list())
    val statuses: StateFlow<List<Status>> = _statuses.asStateFlow()

    private val _filter = MutableStateFlow(ItemFilter.default(_statuses.value))
    val filter: StateFlow<ItemFilter> = _filter.asStateFlow()

    private val _selection = MutableStateFlow(ProjectSelection())
    val selection: StateFlow<ProjectSelection> = _selection.asStateFlow()

    private val _screen = MutableStateFlow<Screen>(Screen.ProjectItems)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _newProjectError = MutableStateFlow<String?>(null)
    val newProjectError: StateFlow<String?> = _newProjectError.asStateFlow()

    init {
        scope.launch { projectRepo.observeAll().collect { _projects.value = it } }
        scope.launch { statusRepo.observeAll().collect { _statuses.value = it } }
    }

    fun toggleStatus(id: Long) = _filter.update {
        it.copy(statusIds = if (id in it.statusIds) it.statusIds - id else it.statusIds + id)
    }

    fun togglePriority(p: Priority) = _filter.update {
        it.copy(priorities = if (p in it.priorities) it.priorities - p else it.priorities + p)
    }

    fun clickProject(id: Long, toggle: Boolean, range: Boolean) {
        val ordered = _projects.value.map { it.project.id }
        _selection.update { it.click(id, ordered, toggle, range) }
    }

    /** Creates and selects a project; returns false (with [newProjectError] set) on failure. */
    fun createProject(name: String): Boolean = try {
        val p = projectRepo.create(name)
        _projects.value = projectRepo.list()
        _selection.value = ProjectSelection().single(p.id)
        _newProjectError.value = null
        true
    } catch (e: RepositoryException) {
        _newProjectError.value = e.message
        false
    }

    fun clearNewProjectError() {
        _newProjectError.value = null
    }

    /** Items of the selected projects matching the current filter, grouped by project. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeItems(): Flow<List<ProjectItemsGroup>> =
        combine(_selection, _filter) { sel, f -> sel.ids to f }
            .flatMapLatest { (ids, f) ->
                if (ids.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList()) else itemRepo.observeItems(ids, f)
            }

    fun openItem(id: Long) {
        _screen.value = Screen.ItemEdit(id)
    }

    fun showList() {
        _screen.value = Screen.ProjectItems
    }

    /** Returns from the edit view to the list. */
    fun closeItem() = showList()

    private val editStates = mutableSetOf<EditItemState>()

    /** Opens the edit state of an item (null if it no longer exists); pair with [closeEditState]. */
    fun openEditState(itemId: Long): EditItemState? =
        EditItemState.open(itemRepo, statusRepo, projectRepo, itemId, scope)?.also {
            synchronized(editStates) { editStates += it }
        }

    /** Flushes pending edits and forgets the state; call when leaving the edit view. */
    fun closeEditState(state: EditItemState) {
        state.flush()
        synchronized(editStates) { editStates -= state }
    }

    /** Writes pending edits of open edit views; call on app close. */
    fun flushEdits() {
        val open = synchronized(editStates) { editStates.toList() }
        open.forEach { it.flush() }
    }

    /** Creates an empty item in [projectId] and opens it. */
    fun newItem(projectId: Long) {
        openItem(itemRepo.create(projectId).id)
    }

    /** Creates an item in the first selected project (in list order); no-op without a selection. */
    fun newItemInFirstSelected() {
        val first = _projects.value.firstOrNull { it.project.id in _selection.value.ids } ?: return
        newItem(first.project.id)
    }

    fun copyItem(id: Long) {
        val item = itemRepo.get(id) ?: return
        clipboard.setText(CopyFormatter.format(item.title, item.body, itemRepo.attachmentNames(id)))
    }

    /** Opens the default mail client with the item's title as subject and its copy text as body. */
    fun emailItem(id: Long) {
        val item = itemRepo.get(id) ?: return
        val text = CopyFormatter.format(item.title, item.body, itemRepo.attachmentNames(id))
        mailLauncher.mail(java.net.URI(ShareFormatter.mailtoUri(item.title, text)))
    }

    /** Opens the native share sheet with the item's copy text and attachment files. */
    fun shareItemNatively(id: Long, anchor: ShareAnchor?) {
        val picker = nativeShare ?: return
        val item = itemRepo.get(id) ?: return
        val text = CopyFormatter.format(item.title, item.body, itemRepo.attachmentNames(id))
        picker.show(text, attachmentPaths(id), anchor)
    }

    /** Asks for a file and writes the item's Markdown (the Copy text) to it as UTF-8. */
    fun saveItemAsMarkdown(id: Long) {
        val item = itemRepo.get(id) ?: return
        val file = saveDialog.chooseFile(ShareFormatter.markdownFileName(item.title)) ?: return
        val text = CopyFormatter.format(item.title, item.body, itemRepo.attachmentNames(id))
        file.writeText(text, Charsets.UTF_8)
    }

    fun completeItem(id: Long) {
        itemRepo.complete(id)
    }

    fun attachmentsOf(itemId: Long): List<Attachment> = attachments?.listForItem(itemId) ?: emptyList()

    fun observeAttachments(itemId: Long): Flow<List<Attachment>> =
        attachments?.observeForItem(itemId) ?: flowOf(emptyList())

    fun attachmentFile(a: Attachment): File = attachments?.fileFor(a) ?: File(a.storedPath)

    /** Copies the files into the item's attachments off the UI thread (what a drop calls). */
    fun addAttachments(itemId: Long, paths: List<String>) {
        val store = attachments ?: return
        scope.launch(Dispatchers.IO) {
            paths.forEach { p ->
                try { store.add(itemId, p) } catch (_: Exception) { /* unreadable or directory: skipped */ }
            }
        }
    }

    fun openAttachment(a: Attachment) = fileOpener.open(attachmentFile(a))

    fun deleteAttachment(id: Long) {
        val store = attachments ?: return
        scope.launch(Dispatchers.IO) { store.delete(id) }
    }
}
