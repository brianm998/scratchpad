package scratchpad.shared.repo

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.model.Clock
import scratchpad.shared.model.ItemFilter
import scratchpad.shared.model.Priority
import scratchpad.shared.model.RepositoryException
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RepositoryTest {
    private var now = 1000L
    private val clock = Clock { now }

    private fun withRepos(block: (ProjectRepository, StatusRepository, ItemRepository) -> Unit) {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try {
            val db = DatabaseFactory.open(tmp)
            block(ProjectRepository(db, clock), StatusRepository(db), ItemRepository(db, clock))
        } finally { tmp.deleteRecursively() }
    }

    @Test fun projectLifecycleAndCounts() = withRepos { projects, _, items ->
        val p = projects.create("  Alpha ")
        assertEquals("Alpha", p.name)
        assertFailsWith<RepositoryException.DuplicateName> { projects.create("Alpha") }
        assertFailsWith<RepositoryException.BlankName> { projects.create("   ") }
        items.create(p.id); items.create(p.id)
        val b = projects.create("Beta")
        assertEquals(listOf("Alpha" to 2L, "Beta" to 0L), projects.list().map { it.project.name to it.itemCount })
        assertFailsWith<RepositoryException.DuplicateName> { projects.rename(b.id, "Alpha") }
        assertEquals("Gamma", projects.rename(b.id, "Gamma").name)
        projects.rename(p.id, "Alpha")
        fun count() = projects.list().first { it.project.id == p.id }.itemCount
        val third = items.create(p.id)
        assertEquals(3L, count())
        items.complete(third.id)
        assertEquals(2L, count())
        assertEquals(2L, runBlocking { projects.observeAll().first() }.first { it.project.id == p.id }.itemCount)
        projects.delete(p.id)
        assertEquals(listOf("Gamma"), projects.list().map { it.project.name })
        assertEquals(listOf("Gamma"), runBlocking { projects.observeAll().first() }.map { it.project.name })
    }

    @Test fun countsOpenItemsOnly() = withRepos { projects, statuses, items ->
        val p = projects.create("A")
        val a = items.create(p.id); val b = items.create(p.id)
        val review = statuses.add("review")
        items.setStatus(a.id, review.id)
        assertEquals(2L, projects.list().single().itemCount)
        items.complete(a.id); items.complete(b.id)
        assertEquals(0L, projects.list().single().itemCount)
    }

    @Test fun newItemDefaults() = withRepos { projects, statuses, items ->
        val it = items.create(projects.create("A").id)
        assertEquals(statuses.initialStatus().id, it.statusId)
        assertEquals(Priority.NORMAL, it.priority)
    }

    @Test fun statusesAdd() = withRepos { _, statuses, _ ->
        statuses.add(" review ")
        assertEquals(listOf("initial", "filed", "done", "review"), statuses.list().map { it.name })
        assertFailsWith<RepositoryException.DuplicateName> { statuses.add("review") }
        assertTrue(statuses.doneStatus().builtIn)
    }

    @Test fun groupingSortingAndFilters() = withRepos { projects, statuses, items ->
        val b = projects.create("Beta")
        val a = projects.create("Alpha")
        fun mk(pid: Long, title: String, pr: Priority, t: Long): Long {
            now = t
            val i = items.create(pid, title)
            items.update(i.id, title, "", pid, i.statusId, pr)
            return i.id
        }
        mk(b.id, "b-low", Priority.LOW, 10)
        mk(a.id, "a-normal-old", Priority.NORMAL, 20)
        mk(a.id, "a-urgent", Priority.URGENT, 30)
        mk(a.id, "a-normal-new", Priority.NORMAL, 40)
        val doneId = mk(a.id, "a-done", Priority.HIGH, 50)
        now = 60
        items.complete(doneId)

        val all = statuses.list()
        val default = ItemFilter.default(all)
        val groups = runBlocking { items.observeItems(emptySet(), default).first() }
        assertEquals(listOf("Alpha", "Beta"), groups.map { it.project.name })
        assertEquals(listOf("a-urgent", "a-normal-new", "a-normal-old"), groups[0].items.map { it.item.title })

        val withDone = default.copy(statusIds = all.map { it.id }.toSet())
        assertEquals(4, runBlocking { items.observeItems(setOf(a.id), withDone).first() }.single().items.size)
        val high = default.copy(priorities = setOf(Priority.URGENT))
        assertEquals(listOf("a-urgent"), runBlocking { items.observeItems(emptySet(), high).first() }.single().items.map { it.item.title })
        val onlyDone = ItemFilter(setOf(statuses.doneStatus().id), Priority.entries.toSet())
        assertEquals(listOf("a-done"), runBlocking { items.observeItems(emptySet(), onlyDone).first() }.single().items.map { it.item.title })
    }

    @Test fun completeReturnsPreviousAndUpdatesBump() = withRepos { projects, statuses, items ->
        val p = projects.create("A")
        now = 100
        val i = items.create(p.id, "t")
        now = 200
        val prev = items.complete(i.id)
        assertEquals(statuses.initialStatus().id, prev)
        val done = items.get(i.id)!!
        assertEquals(statuses.doneStatus().id, done.statusId)
        assertEquals(200, done.updatedAt)
        now = 300
        assertEquals(300, items.update(i.id, "t2", "b", p.id, prev, Priority.HIGH).updatedAt)
        items.delete(i.id)
        assertEquals(null, items.get(i.id))
    }
}
