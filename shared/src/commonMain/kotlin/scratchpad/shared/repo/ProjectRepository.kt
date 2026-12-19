package scratchpad.shared.repo

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import scratchpad.shared.db.ScratchPadDatabase
import scratchpad.shared.model.Clock
import scratchpad.shared.model.Project
import scratchpad.shared.model.ProjectSummary
import scratchpad.shared.model.RepositoryException

class ProjectRepository(
    private val db: ScratchPadDatabase,
    private val clock: Clock = Clock.System,
) {
    private val q get() = db.projectQueries

    private fun checkName(raw: String, exceptId: Long? = null): String {
        val name = raw.trim()
        if (name.isEmpty()) throw RepositoryException.BlankName()
        val existing = q.selectProjectByName(name).executeAsOneOrNull()
        if (existing != null && existing.id != exceptId) throw RepositoryException.DuplicateName(name)
        return name
    }

    fun create(name: String, trailingComment: String = ""): Project = db.transactionWithResult {
        val n = checkName(name)
        val now = clock.nowMillis()
        q.insertProject(n, now, trailingComment)
        Project(q.lastInsertRowId().executeAsOne(), n, now, trailingComment)
    }

    fun get(id: Long): Project? =
        q.selectProjectById(id).executeAsOneOrNull()?.let { Project(it.id, it.name, it.created_at, it.trailing_comment) }

    /** Projects ordered by name with the total number of items in each. */
    fun observeAll(): Flow<List<ProjectSummary>> =
        q.selectProjectsWithCounts().asFlow().mapToList(Dispatchers.Default)
            .map { rows -> rows.map(::toSummary) }

    fun list(): List<ProjectSummary> = q.selectProjectsWithCounts().executeAsList().map(::toSummary)

    private fun toSummary(r: scratchpad.shared.db.SelectProjectsWithCounts) =
        ProjectSummary(Project(r.id, r.name, r.created_at, r.trailing_comment), r.item_count)

    fun rename(id: Long, newName: String): Project = db.transactionWithResult {
        val current = get(id) ?: throw RepositoryException.NotFound("project $id")
        val n = checkName(newName, exceptId = id)
        q.renameProject(n, id)
        current.copy(name = n)
    }

    /** Sets the text appended to the Copy text of the project's items. */
    fun setTrailingComment(id: Long, text: String) {
        q.setTrailingComment(text, id)
    }

    /** Deletes the project and all its items (their attachment rows cascade). */
    fun delete(id: Long) = db.transaction {
        q.deleteItemsOfProject(id)
        q.deleteProject(id)
    }
}
