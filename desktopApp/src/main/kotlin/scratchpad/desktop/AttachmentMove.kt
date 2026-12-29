package scratchpad.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import scratchpad.shared.attach.Attachment
import scratchpad.shared.attach.AttachmentStore
import scratchpad.shared.model.ItemFilter
import scratchpad.shared.model.Priority
import scratchpad.shared.repo.ItemRepository

/** An item the attachment can be moved to. */
data class MoveTarget(val itemId: Long, val title: String, val projectName: String, val createdAt: Long, val updatedAt: Long)

/** Holds the "Move to note…" request of an attachment until it is confirmed or cancelled. */
class AttachmentMove(
    private val itemRepo: ItemRepository,
    private val store: AttachmentStore?,
    private val allStatusIds: () -> Set<Long>,
    private val scope: CoroutineScope,
) {
    private val _pending = MutableStateFlow<Attachment?>(null)
    val pending: StateFlow<Attachment?> = _pending.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun request(a: Attachment) {
        _pending.value = a
    }

    fun cancel() {
        _pending.value = null
    }

    fun dismissError() {
        _error.value = null
    }

    /** Items of every project and status except the attachment's own, most recently edited first. */
    fun targets(): List<MoveTarget> {
        val current = _pending.value?.itemId
        val filter = ItemFilter(allStatusIds(), Priority.entries.toSet())
        return runBlocking { itemRepo.observeItems(emptySet(), filter).first() }
            .flatMap { g -> g.items.map { MoveTarget(it.item.id, it.item.title, g.project.name, it.item.createdAt, it.item.updatedAt) } }
            .filter { it.itemId != current }
            .sortedWith(compareByDescending<MoveTarget> { it.updatedAt }.thenByDescending { it.itemId })
    }

    fun confirm(targetItemId: Long) {
        val a = _pending.value ?: return
        val s = store ?: return
        _pending.value = null
        scope.launch(Dispatchers.IO) {
            try {
                s.move(a.id, targetItemId)
            } catch (e: Exception) {
                _error.value = "Could not move \"${a.originalName}\": ${e.message ?: e::class.simpleName}"
            }
        }
    }
}
