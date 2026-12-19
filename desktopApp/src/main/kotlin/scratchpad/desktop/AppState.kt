package scratchpad.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import scratchpad.shared.model.ItemFilter
import scratchpad.shared.model.Priority
import scratchpad.shared.model.ProjectSelection
import scratchpad.shared.model.ProjectSummary
import scratchpad.shared.model.RepositoryException
import scratchpad.shared.model.Status
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository

sealed interface Screen {
    /** Items of the selected projects (placeholder until the list view lands). */
    data object ProjectItems : Screen
}

/** UI-independent application state; all mutation goes through its methods. */
class AppState(
    private val projectRepo: ProjectRepository,
    private val statusRepo: StatusRepository,
    scope: CoroutineScope,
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
}
