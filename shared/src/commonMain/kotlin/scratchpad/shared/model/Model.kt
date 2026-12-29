package scratchpad.shared.model

/** Source of "now" in epoch milliseconds; injectable for tests. */
fun interface Clock {
    fun nowMillis(): Long

    companion object {
        val System: Clock = Clock { currentEpochMillis() }
    }
}

internal expect fun currentEpochMillis(): Long

/**
 * [trailingComment] is appended to the Copy text of the project's items.
 * Null means the project uses the default from Settings; an empty string
 * means it appends nothing.
 */
data class Project(val id: Long, val name: String, val createdAt: Long, val trailingComment: String? = null)

/** [itemCount] is the number of open (not done) items. */
data class ProjectSummary(val project: Project, val itemCount: Long)

data class Status(val id: Long, val name: String, val builtIn: Boolean, val sortOrder: Long) {
    companion object {
        const val INITIAL = "initial"
        const val DONE = "done"
    }
}

/** [rank] orders priorities for sorting: lower rank comes first (Urgent first). */
enum class Priority(val rank: Int) {
    LOW(3), NORMAL(2), HIGH(1), URGENT(0),
}

data class Item(
    val id: Long,
    val projectId: Long,
    val statusId: Long,
    val priority: Priority,
    val title: String,
    val body: String,
    val createdAt: Long,
    val updatedAt: Long,
)

data class ItemRow(val item: Item, val attachmentCount: Long)

data class ProjectItems(val project: Project, val items: List<ItemRow>)

data class ItemFilter(val statusIds: Set<Long>, val priorities: Set<Priority>) {
    fun matches(item: Item) = item.statusId in statusIds && item.priority in priorities

    companion object {
        /** All statuses except done, all priorities. */
        fun default(statuses: List<Status>) = ItemFilter(
            statusIds = statuses.filter { it.name != Status.DONE }.map { it.id }.toSet(),
            priorities = Priority.entries.toSet(),
        )
    }
}

sealed class RepositoryException(message: String) : Exception(message) {
    class BlankName : RepositoryException("Name must not be blank")
    class DuplicateName(name: String) : RepositoryException("Name already exists: $name")
    class BuiltIn(name: String) : RepositoryException("Built-in status cannot be changed: $name")
    class InUse(name: String, count: Long) : RepositoryException("Status $name is used by $count items")
    class NotFound(what: String) : RepositoryException("Not found: $what")
    class IsFolder(path: String) : RepositoryException("Folders can't be attached: $path")
    class FileMissing(path: String) : RepositoryException("File not found: $path")
}
