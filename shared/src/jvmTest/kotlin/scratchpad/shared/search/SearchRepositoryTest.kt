package scratchpad.shared.search

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.db.ScratchPadDatabase
import scratchpad.shared.model.ItemFilter
import scratchpad.shared.model.Priority
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchRepositoryTest {
    private class Env(val db: ScratchPadDatabase) {
        val projects = ProjectRepository(db)
        val statuses = StatusRepository(db)
        val items = ItemRepository(db)
        val search = SearchRepository(db)
        val project = projects.create("Alpha")

        fun item(title: String, body: String = "") = items.create(project.id, title, body).id
        fun attach(itemId: Long, name: String): Long {
            db.attachmentQueries.insertAttachment(itemId, name, "x/$name", null, 1, 0)
            return db.attachmentQueries.lastInsertRowId().executeAsOne()
        }
        fun filter(withDone: Boolean = false) = ItemFilter(
            statuses.list().filter { withDone || it.name != "done" }.map { it.id }.toSet(),
            Priority.entries.toSet(),
        )
        fun find(
            text: String,
            scope: SearchScope = SearchScope.EVERYTHING,
            has: Boolean = false,
            f: ItemFilter = filter(),
        ): List<Long> = runBlocking { search.search(SearchQuery(text, scope, has, f)).first() }
            .flatMap { g -> g.results.map { it.item.id } }
    }

    private fun env(block: Env.() -> Unit) {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try { Env(DatabaseFactory.open(tmp)).block() } finally { tmp.deleteRecursively() }
    }

    @Test fun fts5IsAvailable() = env {
        val n = db.searchQueries.searchItems("\"zzz\"*").executeAsList().size
        assertEquals(0, n, "FTS5 must be available in the bundled sqlite-jdbc")
    }

    @Test fun matchesTitleBodyAndAttachmentName() = env {
        val t = item("Quarterly report")
        val b = item("Other", "contains the budget numbers")
        val a = item("Third")
        attach(a, "invoice.pdf")
        assertEquals(listOf(t), find("report"))
        assertEquals(listOf(b), find("budget"))
        assertEquals(listOf(a), find("invoice"))
    }

    @Test fun prefixAndCaseInsensitive() = env {
        val t = item("Quarterly Report")
        assertEquals(listOf(t), find("quart"))
        assertEquals(listOf(t), find("REPORT"))
        assertEquals(listOf(t), find("quart rep"))
        assertEquals(emptyList(), find("quart zebra"))
    }

    @Test fun emptyQueryGivesNothing() = env {
        item("x")
        assertEquals(emptyList(), find(""))
        assertEquals(emptyList(), find("   "))
        assertEquals(emptyList(), find("*"))
    }

    @Test fun scopesRestrict() = env {
        val t = item("apple")
        val b = item("x", "apple pie")
        val a = item("y")
        attach(a, "apple.png")
        assertEquals(setOf(t, b, a), find("apple").toSet())
        assertEquals(listOf(t), find("apple", SearchScope.TITLE))
        assertEquals(listOf(b), find("apple", SearchScope.BODY))
        assertEquals(listOf(a), find("apple", SearchScope.ATTACHMENTS))
    }

    @Test fun hasAttachmentsToggle() = env {
        val plain = item("apple")
        val with = item("apple two")
        attach(with, "f.txt")
        assertEquals(setOf(plain, with), find("apple").toSet())
        assertEquals(listOf(with), find("apple", has = true))
    }

    @Test fun doneHiddenUnlessFilteredIn() = env {
        val id = item("apple")
        items.complete(id)
        assertEquals(emptyList(), find("apple"))
        assertEquals(listOf(id), find("apple", f = filter(withDone = true)))
    }

    @Test fun indexFollowsUpdatesAndDeletes() = env {
        val id = item("apple")
        val att = attach(id, "banana.txt")
        assertEquals(listOf(id), find("banana"))
        db.attachmentQueries.deleteAttachment(att)
        assertEquals(emptyList(), find("banana"))
        items.update(id, "cherry", "date", project.id, statuses.initialStatus().id, Priority.HIGH)
        assertEquals(emptyList(), find("apple"))
        assertEquals(listOf(id), find("cherry"))
        assertEquals(listOf(id), find("date"))
        items.delete(id)
        assertEquals(emptyList(), find("cherry"))
    }

    @Test fun specialCharactersDoNotThrow() = env {
        item("say \"hi\" foo-bar", "a*b")
        for (q in listOf("\"", "\"hi", "-", "foo-bar", "*", "a*", "NEAR(", "AND", "OR x", "(", "{title}:", "'", "x:y")) {
            find(q)
            find(q, SearchScope.TITLE)
        }
        assertEquals(1, find("foo-bar").size)
        assertEquals(1, find("\"hi\"").size)
    }

    @Test fun resultDetails() = env {
        val id = item("Big apple pie", "we ate an apple yesterday")
        attach(id, "Apple.png")
        attach(id, "other.txt")
        val g = runBlocking { search.search(SearchQuery("apple", filter = filter())).first() }.single()
        assertEquals("Alpha", g.project.name)
        val r = g.results.single()
        assertEquals(listOf(4..8), r.titleHighlights.map { it.first..it.last })
        assertEquals(listOf("Apple.png"), r.matchingAttachmentNames)
        assertTrue(r.snippet.contains("apple") && !r.snippet.contains("\n"))
    }

    @Test fun dbgAttachmentRowGone() = env {
        val id = item("apple")
        val att = attach(id, "banana.txt")
        db.attachmentQueries.deleteAttachment(att)
        assertEquals(0, db.attachmentQueries.selectAttachmentsForItem(id).executeAsList().size)
    }

    @Test fun dbgDeleteByListedId() = env {
        val id = item("apple")
        attach(id, "banana.txt")
        val real = db.attachmentQueries.selectAttachmentsForItem(id).executeAsOne().id
        db.attachmentQueries.deleteAttachment(real)
        assertEquals(emptyList(), find("banana"))
    }

    @Test fun dbgSecondAttachmentRemains() = env {
        val id = item("apple")
        val a1 = attach(id, "banana.txt")
        attach(id, "cherry.txt")
        db.attachmentQueries.deleteAttachment(a1)
        assertEquals(listOf(id), find("cherry"))
        assertEquals(emptyList(), find("banana"))
    }
}
