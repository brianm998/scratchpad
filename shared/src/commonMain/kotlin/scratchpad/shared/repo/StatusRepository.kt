package scratchpad.shared.repo

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import scratchpad.shared.db.ScratchPadDatabase
import scratchpad.shared.model.RepositoryException
import scratchpad.shared.model.Status

class StatusRepository(private val db: ScratchPadDatabase) {
    private val q get() = db.statusQueries

    private fun map(id: Long, name: String, builtIn: Long, order: Long) =
        Status(id, name, builtIn != 0L, order)

    fun list(): List<Status> =
        q.selectAllStatuses().executeAsList().map { map(it.id, it.name, it.built_in, it.sort_order) }

    fun observeAll(): Flow<List<Status>> =
        q.selectAllStatuses().asFlow().mapToList(Dispatchers.Default)
            .map { rows -> rows.map { map(it.id, it.name, it.built_in, it.sort_order) } }

    fun get(id: Long): Status? =
        q.selectStatusById(id).executeAsOneOrNull()?.let { map(it.id, it.name, it.built_in, it.sort_order) }

    private fun byName(name: String): Status =
        q.selectStatusByName(name).executeAsOneOrNull()?.let { map(it.id, it.name, it.built_in, it.sort_order) }
            ?: throw RepositoryException.NotFound("status $name")

    fun doneStatus(): Status = byName(Status.DONE)

    fun initialStatus(): Status = byName(Status.INITIAL)

    /** Adds a custom status at the end; the name is trimmed and must be unique. */
    fun add(name: String): Status = db.transactionWithResult {
        val n = name.trim()
        if (n.isEmpty()) throw RepositoryException.BlankName()
        if (q.selectStatusByName(n).executeAsOneOrNull() != null) throw RepositoryException.DuplicateName(n)
        q.insertStatus(n)
        byName(n)
    }
}
