package scratchpad.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import scratchpad.shared.repo.ItemRepository

/** An item waiting for the owner to confirm its deletion. */
data class PendingItemDeletion(val itemId: Long, val title: String, val attachmentCount: Int)

/** Holds the delete request of a list row until it is confirmed or cancelled. */
class ItemDeletion(private val itemRepo: ItemRepository, private val scope: CoroutineScope) {
    private val _pending = MutableStateFlow<PendingItemDeletion?>(null)
    val pending: StateFlow<PendingItemDeletion?> = _pending.asStateFlow()

    fun request(id: Long) {
        val item = itemRepo.get(id) ?: return
        _pending.value = PendingItemDeletion(id, item.title, itemRepo.attachmentNames(id).size)
    }

    fun cancel() {
        _pending.value = null
    }

    fun confirm() {
        val p = _pending.value ?: return
        _pending.value = null
        scope.launch(Dispatchers.IO) { itemRepo.delete(p.itemId) }
    }
}
