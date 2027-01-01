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
import scratchpad.shared.settings.EditingMode
import scratchpad.shared.settings.SettingsRepository
import scratchpad.desktop.ui.edit.EditItemState
import scratchpad.desktop.ui.edit.EditField
import scratchpad.shared.nav.FocusedField
import scratchpad.shared.nav.NavEntry
import scratchpad.shared.nav.NavFilter
import scratchpad.shared.nav.NavSearch
import scratchpad.shared.search.SearchQuery
import scratchpad.shared.search.SearchRepository
import scratchpad.shared.search.SearchResultGroup
import scratchpad.shared.search.SearchScope
import scratchpad.shared.nav.NavStateRepository
import scratchpad.shared.nav.NavigationHistory
import scratchpad.shared.nav.Screen as NavScreen

sealed interface Screen {
    /** Grouped item list of the selected projects. */
    data object ProjectItems : Screen

    /** Edit view of one item. */
    data class ItemEdit(val itemId: Long) : Screen

    /** Search results; the query lives in [AppState.activeSearch]. */
    data object Search : Screen
    /** Settings view. */
    data object Settings : Screen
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
    private val navRepo: NavStateRepository? = null,
    private val searchRepo: SearchRepository? = null,
    private val searchDebounceMillis: Long = 250,
    private val settingsRepo: SettingsRepository? = null,
    /** Shown in the settings view; null when unknown. */
    val dataDir: File? = null,
    /** Builds the key handler of an editing mode; tests substitute their own. */
    val keyHandlerFactory: (EditingMode) -> scratchpad.shared.keys.KeyHandler =
        scratchpad.shared.keys.KeyHandlerFactory.withSharedSearches(),
) {
    /** The system clipboard as seen by key handlers. */
    val clipboardPort: scratchpad.shared.keys.ClipboardPort = object : scratchpad.shared.keys.ClipboardPort {
        override fun read(): String? = clipboard.getText()
        override fun write(text: String) = clipboard.setText(text)
    }

    /** The chosen font family and size. */
    val fonts = scratchpad.desktop.ui.FontState(settingsRepo)

    private val _editingMode = MutableStateFlow(settingsRepo?.editingMode() ?: EditingMode.NATIVE)

    /** The chosen editing mode; text fields read this and switch immediately. */
    val editingMode: StateFlow<EditingMode> = _editingMode.asStateFlow()

    fun setEditingMode(mode: EditingMode) {
        settingsRepo?.setEditingMode(mode)
        _editingMode.value = mode
    }


    private val _defaultTrailingComment =
        MutableStateFlow(settingsRepo?.defaultTrailingComment() ?: SettingsRepository.DEFAULT_TRAILING_COMMENT)

    /** Trailing comment appended on Copy for projects that have no comment of their own. */
    val defaultTrailingComment: StateFlow<String> = _defaultTrailingComment.asStateFlow()

    fun setDefaultTrailingComment(text: String) {
        settingsRepo?.setDefaultTrailingComment(text)
        _defaultTrailingComment.value = text
    }

    /** Sets the project's own trailing comment ("" for none), or null to use the default. */
    fun setProjectTrailingComment(projectId: Long, text: String?) {
        projectRepo.setTrailingComment(projectId, text)
        _projects.value = projectRepo.list()
    }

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

    private val history: NavigationHistory = navRepo?.load() ?: NavigationHistory()

    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()
    private val _canGoForward = MutableStateFlow(false)
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    /** Bumped when a history move (back/forward/restore) happens; screens re-create from the entry on change. */
    private val _restoreToken = MutableStateFlow(0)
    val restoreToken: StateFlow<Int> = _restoreToken.asStateFlow()

    /** Text in the search box (updates on every keystroke). */
    private val _searchInput = MutableStateFlow("")
    val searchInput: StateFlow<String> = _searchInput.asStateFlow()

    /** The search shown (or last shown) in the results view: text, scope and the attachments toggle. */
    private val _activeSearch = MutableStateFlow(NavSearch())
    val activeSearch: StateFlow<NavSearch> = _activeSearch.asStateFlow()

    /** Bumped by Cmd/Ctrl-F; the search box focuses itself on change. */
    private val _searchFocusRequest = MutableStateFlow(0)
    val searchFocusRequest: StateFlow<Int> = _searchFocusRequest.asStateFlow()

    private var searchJob: kotlinx.coroutines.Job? = null

    val itemDeletion = ItemDeletion(itemRepo, scope)
    val attachmentAdding = AttachmentAdding(attachments, scope)
    val attachmentMove = AttachmentMove(itemRepo, attachments, { _statuses.value.map { it.id }.toSet() }, scope)
    /** Set by the list view: returns (firstVisibleItemIndex, firstVisibleItemScrollOffset). */
    @Volatile var listScrollSource: (() -> Pair<Int, Int>)? = null

    /** Set by the edit view: the open edit state, for focus and cursor. */
    @Volatile var editSource: EditItemState? = null

    init {
        restoreInitial()
        scope.launch { projectRepo.observeAll().collect { _projects.value = it } }
        scope.launch { statusRepo.observeAll().collect { _statuses.value = it } }
    }

    fun toggleStatus(id: Long) {
        _filter.update { it.copy(statusIds = if (id in it.statusIds) it.statusIds - id else it.statusIds + id) }
        pushCurrentScreen()
    }

    fun togglePriority(p: Priority) {
        _filter.update { it.copy(priorities = if (p in it.priorities) it.priorities - p else it.priorities + p) }
        pushCurrentScreen()
    }

    fun clickProject(id: Long, toggle: Boolean, range: Boolean) {
        val ordered = _projects.value.map { it.project.id }
        _selection.update { it.click(id, ordered, toggle, range) }
        pushCurrentScreen()
    }

    // ---- navigation history ----

    private fun entryFor(screen: Screen) = NavEntry(
        screen = when (screen) {
            Screen.ProjectItems -> NavScreen.LIST
            is Screen.ItemEdit -> NavScreen.EDIT
            Screen.Search -> NavScreen.SEARCH
            Screen.Settings -> NavScreen.SETTINGS
        },
        search = if (screen == Screen.Search) _activeSearch.value else null,
        projectIds = _selection.value.ids.sorted(),
        itemId = (screen as? Screen.ItemEdit)?.itemId,
        filter = NavFilter(_filter.value.statusIds, _filter.value.priorities),
    )

    /** Entry with the saved view state (scroll, focus, cursor) cleared, for comparing targets. */
    private fun NavEntry.target() = copy(
        scrollIndex = 0, scrollOffset = 0, focusedField = null, cursorStart = 0, cursorEnd = 0,
    )

    /** Writes scroll, focus and cursor of the visible screen into the current history entry. */
    private fun captureCurrent() {
        val scroll = listScrollSource?.invoke()
        val edit = editSource
        history.updateCurrent { e ->
            when (e.screen) {
                NavScreen.LIST, NavScreen.SEARCH -> if (scroll != null) e.copy(scrollIndex = scroll.first, scrollOffset = scroll.second) else e
                NavScreen.EDIT -> {
                    val sel = edit?.takeIf { it.itemId == e.itemId }?.focusedSelection
                    val field = edit?.takeIf { it.itemId == e.itemId }?.focusedField
                    if (edit != null && edit.itemId == e.itemId) {
                        e.copy(
                            focusedField = field?.let { if (it == EditField.TITLE) FocusedField.TITLE else FocusedField.BODY },
                            cursorStart = sel?.start ?: 0,
                            cursorEnd = sel?.end ?: 0,
                        )
                    } else {
                        e
                    }
                }
                else -> e
            }
        }
    }

    private fun refreshNavFlags() {
        _canGoBack.value = history.canGoBack
        _canGoForward.value = history.canGoForward
    }

    private fun persistNav() {
        navRepo?.save(history)
        refreshNavFlags()
    }

    /** Saves the view state of the current entry, pushes the entry for [screen] and persists. */
    private fun push(screen: Screen) {
        captureCurrent()
        val entry = entryFor(screen)
        _screen.value = screen
        if (history.current?.target() != entry) history.navigate(entry)
        persistNav()
    }

    private fun pushCurrentScreen() = push(_screen.value)

    private fun isValid(e: NavEntry): Boolean = when (e.screen) {
        NavScreen.EDIT -> e.itemId != null && itemRepo.get(e.itemId!!) != null
        NavScreen.LIST -> e.projectIds.isEmpty() || projectRepo.list().any { it.project.id in e.projectIds }
        else -> true
    }

    private fun apply(e: NavEntry) {
        val existing = projectRepo.list().map { it.project.id }.toSet()
        val ids = e.projectIds.filter { it in existing }
        _selection.value = ProjectSelection(ids.toSet(), ids.lastOrNull())
        _filter.value = ItemFilter(e.filter.statusIds, e.filter.priorities)
        _screen.value = when (e.screen) {
            NavScreen.EDIT -> e.itemId?.let { Screen.ItemEdit(it) } ?: Screen.ProjectItems
            NavScreen.SEARCH -> {
                val s = e.search ?: NavSearch()
                _activeSearch.value = s
                _searchInput.value = s.text
                Screen.Search
            }
            NavScreen.SETTINGS -> {
                clearSearchState()
                Screen.Settings
            }
            NavScreen.LIST -> {
                clearSearchState()
                Screen.ProjectItems
            }
        }
    }

    private fun restoreInitial() {
        var e = history.current
        if (e != null && !isValid(e)) e = history.back(::isValid)
        if (e == null) {
            history.navigate(entryFor(Screen.ProjectItems))
        } else {
            apply(e)
        }
        persistNav()
    }

    /** The history entry being shown; screens read their saved scroll and cursor from it. */
    fun currentEntry(): NavEntry? = history.current

    fun goBack() {
        if (!history.canGoBack) return
        captureCurrent()
        val e = history.back(::isValid) ?: return
        moveTo(e)
    }

    fun goForward() {
        if (!history.canGoForward) return
        captureCurrent()
        val e = history.forward(::isValid) ?: return
        moveTo(e)
    }

    private fun moveTo(e: NavEntry) {
        apply(e)
        persistNav()
        _restoreToken.update { it + 1 }
    }

    /** Creates and selects a project; returns false (with [newProjectError] set) on failure. */
    fun createProject(name: String): Boolean = try {
        val p = projectRepo.create(name)
        _projects.value = projectRepo.list()
        _selection.value = ProjectSelection().single(p.id)
        pushCurrentScreen()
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

    private fun clearSearchState() {
        searchJob?.cancel()
        _searchInput.value = ""
        _activeSearch.value = NavSearch()
    }

    fun requestSearchFocus() = _searchFocusRequest.update { it + 1 }

    /** Called on every keystroke in the search box; searches after the debounce. */
    fun setSearchText(text: String) {
        _searchInput.value = text
        searchJob?.cancel()
        searchJob = scope.launch {
            kotlinx.coroutines.delay(searchDebounceMillis)
            runSearch()
        }
    }

    fun setSearchScope(scope: SearchScope) {
        _activeSearch.update { it.copy(scope = scope.name) }
        if (_searchInput.value.isNotBlank()) runSearch()
    }

    fun toggleHasAttachments() {
        _activeSearch.update { it.copy(hasAttachments = !it.hasAttachments) }
        if (_searchInput.value.isNotBlank()) runSearch()
    }

    /** Applies the typed text now: shows the results, replacing the current entry while already searching. */
    fun runSearch() {
        searchJob?.cancel()
        val text = _searchInput.value
        if (text.isBlank()) {
            clearSearch()
            return
        }
        _activeSearch.update { it.copy(text = text) }
        if (_screen.value == Screen.Search && history.current?.screen == NavScreen.SEARCH) {
            val entry = entryFor(Screen.Search)
            history.updateCurrent { entry }
            persistNav()
        } else {
            push(Screen.Search)
        }
    }

    /** Clears the box and, when results are shown, returns to the entry that preceded the search. */
    fun clearSearch() {
        searchJob?.cancel()
        val wasSearching = _screen.value == Screen.Search
        _searchInput.value = ""
        _activeSearch.update { it.copy(text = "") }
        if (!wasSearching) return
        captureCurrent()
        val e = history.back { it.screen != NavScreen.SEARCH && isValid(it) }
        if (e == null) {
            clearSearchState()
            push(Screen.ProjectItems)
        } else {
            moveTo(e)
        }
    }

    /** Results of the active search, grouped by project; empty without a search repository. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeSearch(): Flow<List<SearchResultGroup>> =
        combine(_activeSearch, _filter) { s, f -> s to f }.flatMapLatest { (s, f) ->
            val repo = searchRepo
            if (repo == null || s.text.isBlank()) {
                flowOf(emptyList())
            } else {
                val scope = SearchScope.entries.firstOrNull { it.name == s.scope } ?: SearchScope.EVERYTHING
                repo.search(SearchQuery(s.text, scope, s.hasAttachments, f))
            }
        }

    fun openItem(id: Long) = push(Screen.ItemEdit(id))

    fun openSettings() = push(Screen.Settings)

    /** Opens the data folder with the system file manager. */
    fun openDataFolder() {
        dataDir?.let { fileOpener.open(it) }
    }

    /** Number of items in a status. */
    fun statusUsage(id: Long): Long = statusRepo.usageCount(id)

    /** Runs a status change; returns an error message, or null on success. */
    private fun statusChange(block: () -> Unit): String? = try {
        block()
        _statuses.value = statusRepo.list()
        null
    } catch (e: RepositoryException) {
        e.message
    }

    fun addStatus(name: String): String? = statusChange { statusRepo.add(name) }

    fun renameStatus(id: Long, name: String): String? = statusChange { statusRepo.rename(id, name) }

    /** Deletes a status, moving its items to [moveItemsTo] when it is in use. */
    fun deleteStatus(id: Long, moveItemsTo: Long?): String? = statusChange {
        statusRepo.delete(id, moveItemsTo)
        _filter.update { it.copy(statusIds = it.statusIds - id) }
    }

    fun showList() = push(Screen.ProjectItems)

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
        captureCurrent()
        navRepo?.save(history)
    }

    /** Creates an empty item in [projectId] and opens it. */
    fun newItem(projectId: Long) {
        val id = itemRepo.create(projectId).id
        synchronized(newItemIds) { newItemIds += id }
        openItem(id)
    }

    private val newItemIds = mutableSetOf<Long>()

    /** True for an item created in this session; vi mode opens it in Insert mode. */
    fun isNewItem(id: Long): Boolean = synchronized(newItemIds) { id in newItemIds }

    /** Creates an item in the first selected project (in list order); no-op without a selection. */
    fun newItemInFirstSelected() {
        val first = _projects.value.firstOrNull { it.project.id in _selection.value.ids } ?: return
        newItem(first.project.id)
    }

    fun copyItem(id: Long) {
        val item = itemRepo.get(id) ?: return
        val comment = projectRepo.get(item.projectId)?.trailingComment ?: _defaultTrailingComment.value
        val attachments = attachmentsOf(id)
        // The image goes on the clipboard only once it decodes, so the text is
        // built after encodePng: an image that could not be decoded (HEIC, SVG)
        // is listed with its path like any attachment that stayed off.
        val candidate = CopyFormatter.clipboardImage(attachments)
        val png = candidate?.let { encodePng(attachmentFile(it)) }
        val onClipboard = if (png != null) candidate else null
        // The file list is independent of decoding: an undecodable image (HEIC,
        // SVG) still brings the other attachments along. A stored file that is
        // gone is left out rather than failing the copy.
        val files = CopyFormatter.files(attachments).map { attachmentFile(it) }.filter { it.exists() }
        val text = CopyFormatter.copyText(item.title, item.body, attachments, onClipboard, { attachmentFile(it).absolutePath }, comment)
        clipboard.setItem(text, png, files)
    }

    /** PNG bytes of the image file, or null when it cannot be read or decoded (HEIC, SVG, ...). */
    private fun encodePng(file: File): ByteArray? = try {
        val img = javax.imageio.ImageIO.read(file)
        if (img == null) null else java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(img, "png", it) }.toByteArray()
    } catch (_: Exception) {
        null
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
        attachmentAdding.add(itemId, paths)
    }

    fun openAttachment(a: Attachment) = fileOpener.open(attachmentFile(a))

    fun deleteAttachment(id: Long) {
        val store = attachments ?: return
        scope.launch(Dispatchers.IO) { store.delete(id) }
    }
}
