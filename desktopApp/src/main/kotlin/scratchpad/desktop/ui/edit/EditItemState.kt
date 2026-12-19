package scratchpad.desktop.ui.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import scratchpad.shared.model.Priority
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository

const val AUTOSAVE_DEBOUNCE_MILLIS = 500L

enum class EditField { TITLE, BODY }

/**
 * State holder of the edit view. Title/body writes are debounced; pickers write at once.
 * Call [flush] when leaving the view and on app close.
 */
class EditItemState private constructor(
    private val itemRepo: ItemRepository,
    private val statusRepo: StatusRepository,
    private val projectRepo: ProjectRepository,
    val itemId: Long,
    private val scope: CoroutineScope,
    private val debounceMillis: Long,
    initial: scratchpad.shared.model.Item,
) {
    var title by mutableStateOf(TextFieldValue(initial.title, TextRange(initial.title.length)))
        private set
    var body by mutableStateOf(TextFieldValue(initial.body, TextRange(initial.body.length)))
        private set
    var projectId by mutableStateOf(initial.projectId)
        private set
    var statusId by mutableStateOf(initial.statusId)
        private set
    var priority by mutableStateOf(initial.priority)
        private set

    /** The field that currently has focus, or null. */
    var focusedField: EditField? by mutableStateOf(null)

    /** Selection (cursor when collapsed) of the focused field, or null without focus. */
    val focusedSelection: TextRange?
        get() = when (focusedField) {
            EditField.TITLE -> title.selection
            EditField.BODY -> body.selection
            null -> null
        }

    /** Puts the cursor/selection back into [field] (clamped to the text) and marks it focused. */
    fun restoreSelection(field: EditField, start: Int, end: Int) {
        fun clamp(v: TextFieldValue) =
            v.copy(selection = TextRange(start.coerceIn(0, v.text.length), end.coerceIn(0, v.text.length)))
        when (field) {
            EditField.TITLE -> title = clamp(title)
            EditField.BODY -> body = clamp(body)
        }
        focusedField = field
    }

    private val lock = Any()
    private var dirty = false
    private var job: Job? = null

    fun onTitleChange(v: TextFieldValue) {
        val changed = v.text != title.text
        title = v.copy(text = v.text.replace("\n", " "))
        if (changed) scheduleSave()
    }

    fun onBodyChange(v: TextFieldValue) {
        val changed = v.text != body.text
        body = v
        if (changed) scheduleSave()
    }

    fun selectProject(id: Long) {
        projectId = id
        flushNow()
    }

    fun selectStatus(id: Long) {
        statusId = id
        flushNow()
    }

    fun selectPriority(p: Priority) {
        priority = p
        flushNow()
    }

    /** Creates a project and assigns the item to it; throws RepositoryException on a bad name. */
    fun createProjectAndAssign(name: String) {
        selectProject(projectRepo.create(name).id)
    }

    /** Adds a status and assigns it; throws RepositoryException on a bad name. */
    fun createStatusAndAssign(name: String) {
        selectStatus(statusRepo.add(name).id)
    }

    /** Completes the item (saving pending edits first) and returns the previous status id. */
    fun complete(): Long {
        flush()
        val previous = itemRepo.complete(itemId)
        statusId = statusRepo.doneStatus().id
        return previous
    }

    /** Restores the status that [complete] replaced. */
    fun undoComplete(previousStatusId: Long) {
        itemRepo.setStatus(itemId, previousStatusId)
        statusId = previousStatusId
    }

    private fun scheduleSave() {
        synchronized(lock) {
            dirty = true
            job?.cancel()
            job = scope.launch {
                delay(debounceMillis)
                flush()
            }
        }
    }

    private fun flushNow() {
        synchronized(lock) { dirty = true }
        flush()
    }

    /** Writes pending changes immediately. */
    fun flush() {
        synchronized(lock) {
            job?.cancel()
            job = null
            if (!dirty) return
            dirty = false
            itemRepo.update(itemId, title.text, body.text, projectId, statusId, priority)
        }
    }

    companion object {
        /** Returns null when the item no longer exists. */
        fun open(
            itemRepo: ItemRepository,
            statusRepo: StatusRepository,
            projectRepo: ProjectRepository,
            itemId: Long,
            scope: CoroutineScope,
            debounceMillis: Long = AUTOSAVE_DEBOUNCE_MILLIS,
        ): EditItemState? {
            val item = itemRepo.get(itemId) ?: return null
            return EditItemState(itemRepo, statusRepo, projectRepo, itemId, scope, debounceMillis, item)
        }
    }
}
