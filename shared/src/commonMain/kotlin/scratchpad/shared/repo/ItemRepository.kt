package scratchpad.shared.repo

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import scratchpad.shared.attach.AttachmentFileCleaner
import scratchpad.shared.db.ScratchPadDatabase
import scratchpad.shared.model.Clock
import scratchpad.shared.model.Item
import scratchpad.shared.model.ItemFilter
import scratchpad.shared.model.ItemRow
import scratchpad.shared.model.Priority
import scratchpad.shared.model.Project
import scratchpad.shared.model.ProjectItems
import scratchpad.shared.model.RepositoryException

class ItemRepository(
    private val db: ScratchPadDatabase,
    private val clock: Clock = Clock.System,
    private val attachmentFiles: AttachmentFileCleaner = AttachmentFileCleaner.None,
) {
    private val q get() = db.itemQueries
    private val statuses = StatusRepository(db)

    /** Creates an empty item in [projectId] with the initial status and Normal priority. */
    fun create(projectId: Long, title: String = "", body: String = ""): Item = db.transactionWithResult {
        db.projectQueries.selectProjectById(projectId).executeAsOneOrNull()
            ?: throw RepositoryException.NotFound("project $projectId")
        val now = clock.nowMillis()
        q.insertItem(projectId, statuses.initialStatus().id, Priority.NORMAL.name, title, body, now, now)
        get(q.lastInsertRowId().executeAsOne())!!
    }

    fun get(id: Long): Item? = q.selectItemById(id).executeAsOneOrNull()?.let {
        Item(it.id, it.project_id, it.status_id, Priority.valueOf(it.priority), it.title, it.body, it.created_at, it.updated_at)
    }

    /** Replaces the editable fields and bumps updated_at. */
    fun update(
        id: Long,
        title: String,
        body: String,
        projectId: Long,
        statusId: Long,
        priority: Priority,
    ): Item = db.transactionWithResult {
        get(id) ?: throw RepositoryException.NotFound("item $id")
        q.updateItem(title, body, projectId, statusId, priority.name, clock.nowMillis(), id)
        get(id)!!
    }

    /** Deletes the item, its attachment rows (cascade) and its stored attachment files. */
    fun delete(id: Long) {
        q.deleteItem(id)
        attachmentFiles.deleteItemFiles(id)
    }

    /** Original file names of the item's attachments, in the order they were added. */
    fun attachmentNames(itemId: Long): List<String> = q.selectAttachmentNames(itemId).executeAsList()

    /** Marks the item done and returns its previous status id so the caller can undo. */
    fun complete(id: Long): Long = db.transactionWithResult {
        val item = get(id) ?: throw RepositoryException.NotFound("item $id")
        q.updateItemStatus(statuses.doneStatus().id, clock.nowMillis(), id)
        item.statusId
    }

    /** Restores a status (e.g. undo of [complete]); bumps updated_at. */
    fun setStatus(id: Long, statusId: Long) = q.updateItemStatus(statusId, clock.nowMillis(), id)

    /**
     * Items of the given projects (empty set = all projects) matching [filter], grouped by
     * project (ordered by name; empty groups omitted), each sorted by priority (Urgent first)
     * then updated_at descending.
     */
    fun observeItems(projectIds: Set<Long>, filter: ItemFilter): Flow<List<ProjectItems>> =
        q.selectItemRows().asFlow().mapToList(Dispatchers.Default).map { rows ->
            val matching = rows.filter { projectIds.isEmpty() || it.project_id in projectIds }
                .map {
                    Triple(
                        it.project_id to it.project_name,
                        ItemRow(
                            Item(
                                it.id, it.project_id, it.status_id, Priority.valueOf(it.priority),
                                it.title, it.body, it.created_at, it.updated_at,
                            ),
                            it.attachment_count,
                        ),
                        it.id,
                    )
                }
                .filter { filter.matches(it.second.item) }
            matching.groupBy { it.first }
                .map { (key, group) ->
                    val project = db.projectQueries.selectProjectById(key.first).executeAsOne()
                    ProjectItems(
                        Project(project.id, project.name, project.created_at, ProjectRepository.override(project.has_trailing_comment, project.trailing_comment)),
                        group.map { it.second }.sortedWith(
                            compareBy<ItemRow> { it.item.priority.rank }
                                .thenByDescending { it.item.updatedAt }
                                .thenByDescending { it.item.id },
                        ),
                    )
                }
                .sortedWith(compareBy<ProjectItems, String>(String.CASE_INSENSITIVE_ORDER) { it.project.name }.thenBy { it.project.id })
        }
}
