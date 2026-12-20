package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.shared.attach.AttachmentStore
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.search.SearchRepository
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SearchUiTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val store = AttachmentStore(dir, db)
        val state = AppState(
            projects, StatusRepository(db), items, FakeClipboard(), scope,
            attachments = store, searchRepo = SearchRepository(db), searchDebounceMillis = 10,
            navRepo = scratchpad.shared.nav.NavStateRepository(db),
        )
        val alpha = projects.create("Alpha")
        val beta = projects.create("Beta")
        val a1 = items.create(alpha.id, "Apple pie", "bake with cinnamon")
        val a2 = items.create(alpha.id, "Garden", "plant an apple tree")
        val b1 = items.create(beta.id, "Cinnamon rolls", "apple filling")
        val b2 = items.create(beta.id, "Taxes", "file the forms")
        init {
            val src = File(Files.createTempDirectory("src").toFile(), "receipt-zebra.txt").apply { writeText("x") }
            store.add(b2.id, src.path)
        }
    }

    private fun eventually(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(25)
        assertTrue(check(), "condition not reached")
    }

    private fun androidx.compose.ui.test.ComposeUiTest.exists(tag: String) =
        onAllNodesWithTagCount(tag) > 0

    private fun androidx.compose.ui.test.ComposeUiTest.onAllNodesWithTagCount(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size

    private fun androidx.compose.ui.test.ComposeUiTest.type(text: String) {
        onNodeWithTag("search-field").performTextInput(text)
        waitUntil(timeoutMillis = 5000) { state0?.screen?.value == Screen.Search }
        waitForIdle()
    }

    private var state0: AppState? = null

    @Test
    fun searchOpenResultBackAndClear() = runComposeUiTest {
        val f = Fixture()
        state0 = f.state
        f.state.clickProject(f.alpha.id, false, false)
        setContent { App(f.state) }
        waitForIdle()
        type("apple")
        waitUntil(timeoutMillis = 5000) { exists("search-result-${f.b1.id}") }
        listOf(f.a1, f.a2, f.b1).forEach { onNodeWithTag("search-result-${it.id}").assertIsDisplayed() }
        assertTrue(exists("search-header-${f.alpha.id}") && exists("search-header-${f.beta.id}"))
        assertEquals(0, onAllNodesWithTagCount("search-result-${f.b2.id}"))

        // Title scope narrows.
        onNodeWithTag("search-scope-TITLE").performClick()
        waitUntil(timeoutMillis = 5000) { !exists("search-result-${f.a2.id}") }
        assertTrue(exists("search-result-${f.a1.id}"))
        assertEquals(0, onAllNodesWithTagCount("search-result-${f.b1.id}"))
        onNodeWithTag("search-scope-EVERYTHING").performClick()
        waitUntil(timeoutMillis = 5000) { exists("search-result-${f.a2.id}") }

        // Open a result, then back.
        onNodeWithTag("search-result-${f.a2.id}").performClick()
        waitUntil(timeoutMillis = 5000) { f.state.screen.value is Screen.ItemEdit }
        f.state.goBack()
        waitUntil(timeoutMillis = 5000) { exists("search-result-${f.a2.id}") }
        assertEquals(Screen.Search, f.state.screen.value)

        // Clear returns to the previous list screen.
        onNodeWithTag("search-clear").performClick()
        waitUntil(timeoutMillis = 5000) { f.state.screen.value == Screen.ProjectItems }
        assertEquals("", f.state.searchInput.value)
        f.scope.cancel()
    }

    @Test
    fun deletingResultItemRemovesItFromResults() = runComposeUiTest {
        val f = Fixture()
        state0 = f.state
        f.state.clickProject(f.alpha.id, false, false)
        setContent { App(f.state) }
        waitForIdle()
        type("apple")
        waitUntil(timeoutMillis = 5000) { exists("search-result-${f.a1.id}") }

        f.state.itemDeletion.request(f.a1.id)
        f.state.itemDeletion.confirm()
        waitUntil(timeoutMillis = 5000) { !exists("search-result-${f.a1.id}") }
        assertTrue(exists("search-result-${f.a2.id}"))
        assertTrue(exists("search-result-${f.b1.id}"))
        f.scope.cancel()
    }

    @Test
    fun attachmentNameSearchAndHasAttachments() = runComposeUiTest {
        val f = Fixture()
        state0 = f.state
        setContent { App(f.state) }
        waitForIdle()
        type("zebra")
        waitUntil(timeoutMillis = 5000) { exists("search-result-${f.b2.id}") }
        assertTrue(exists("search-attachment-${f.b2.id}"))
        f.scope.cancel()
    }

    @Test
    fun hasAttachmentsFilters() = runComposeUiTest {
        val f = Fixture()
        state0 = f.state
        setContent { App(f.state) }
        waitForIdle()
        f.store.add(f.b1.id, File(Files.createTempDirectory("src").toFile(), "x.txt").apply { writeText("x") }.path)
        type("cinnamon")
        waitUntil(timeoutMillis = 5000) { exists("search-result-${f.a1.id}") && exists("search-result-${f.b1.id}") }
        onNodeWithTag("search-has-attachments").performClick()
        waitUntil(timeoutMillis = 5000) { f.state.activeSearch.value.hasAttachments }
        waitUntil(timeoutMillis = 5000) { !exists("search-result-${f.a1.id}") && exists("search-result-${f.b1.id}") }
        f.scope.cancel()
    }
}
