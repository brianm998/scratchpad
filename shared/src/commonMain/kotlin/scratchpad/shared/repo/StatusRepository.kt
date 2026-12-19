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

    /** Number of items currently in the status. */
    fun usageCount(id: Long): Long = q.countItemsWithStatus(id).executeAsOne()

    /** Renames a custom status; built-ins are rejected. */
    fun rename(id: Long, name: String): Status = db.transactionWithResult {
        val s = get(id) ?: throw RepositoryException.NotFound("status $id")
        if (s.builtIn) throw RepositoryException.BuiltIn(s.name)
        val n = name.trim()
        if (n.isEmpty()) throw RepositoryException.BlankName()
        val other = q.selectStatusByName(n).executeAsOneOrNull()
        if (other != null && other.id != id) throw RepositoryException.DuplicateName(n)
        q.renameStatus(n, id)
        get(id)!!
    }

    /**
     * Deletes a custom status. Items in it move to [moveItemsTo]; without a target a status in use is
     * refused. Built-ins are rejected.
     */
    fun delete(id: Long, moveItemsTo: Long? = null) {
        db.transaction {
            val s = get(id) ?: throw RepositoryException.NotFound("status $id")
            if (s.builtIn) throw RepositoryException.BuiltIn(s.name)
            val count = usageCount(id)
            if (count > 0) {
                if (moveItemsTo == null || moveItemsTo == id) throw RepositoryException.InUse(s.name, count)
                if (get(moveItemsTo) == null) throw RepositoryException.NotFound("status $moveItemsTo")
                q.reassignItems(moveItemsTo, id)
            }
            q.deleteStatus(id)
        }
    }
}
