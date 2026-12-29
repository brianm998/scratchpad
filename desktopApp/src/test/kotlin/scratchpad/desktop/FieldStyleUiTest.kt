package scratchpad.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import kotlin.math.abs
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import scratchpad.desktop.ui.FieldStyle
import scratchpad.desktop.ui.edit.NewNameDialog
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.model.RepositoryException
import scratchpad.shared.nav.NavStateRepository
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.SettingsRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FieldStyleUiTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val state = AppState(
            projects, StatusRepository(db), items, FakeClipboard(), scope,
            navRepo = NavStateRepository(db), settingsRepo = SettingsRepository(db),
        )
    }

    private fun ImageBitmap.fill(): Color = toPixelMap().let { it[width / 2, height / 2] }

    /**
     * Pixels along the middle lines, nearest to each side: top and bottom scan the centre column's
     * upper and lower half, left and right the centre row's halves (a field's box may include
     * supporting text below the outline, so the bottom edge is not always the image's last row).
     */
    private fun ImageBitmap.sides(): List<List<Color>> = toPixelMap().let { p ->
        listOf(
            (0 until height / 2).map { p[width / 2, it] },
            (height / 2 until height).map { p[width / 2, it] },
            (0 until 4).map { p[it, height / 4] },
            (0 until 4).map { p[width - 1 - it, height / 4] },
        )
    }

    /** With [exact] false, a side passes when a pixel is within a few levels of [color] (edges may be antialiased). */
    private fun assertBorder(img: ImageBitmap, color: Color, exact: Boolean = true) {
        fun near(c: Color) = abs(c.red - color.red) < 0.1f && abs(c.green - color.green) < 0.1f && abs(c.blue - color.blue) < 0.1f
        img.sides().forEachIndexed { i, side ->
            assertTrue(side.any { if (exact) it == color else near(it) && it != Color.White }, "side $i has no $color: ${side.distinct()}")
        }
    }

    private fun assertNoBorder(img: ImageBitmap, color: Color) {
        img.sides().forEach { side -> assertTrue(color !in side, "unexpected $color: ${side.distinct()}") }
    }

    @Test
    fun editFieldsAreWhiteWithGrayBorderDarkerWhenFocused() = runComposeUiTest {
        val f = Fixture()
        val p = f.projects.create("Alpha")
        val item = f.items.create(p.id, "")
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        f.state.openItem(item.id)
        waitForIdle()
        onNodeWithTag("edit-body").performClick()
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        val title = onNodeWithTag("edit-title").captureToImage()
        val body = onNodeWithTag("edit-body").captureToImage()
        assertEquals(FieldStyle.Container, title.fill())
        assertEquals(FieldStyle.Container, body.fill())
        assertBorder(title, FieldStyle.UnfocusedBorder, exact = false)
        assertNoBorder(title, FieldStyle.FocusedBorder)
        assertBorder(body, FieldStyle.FocusedBorder)
        assertNoBorder(body, FieldStyle.UnfocusedBorder)

        onNodeWithTag("edit-title").performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        val titleFocused = onNodeWithTag("edit-title").captureToImage()
        val bodyUnfocused = onNodeWithTag("edit-body").captureToImage()
        assertBorder(titleFocused, FieldStyle.FocusedBorder)
        assertBorder(bodyUnfocused, FieldStyle.UnfocusedBorder, exact = false)
        assertNoBorder(bodyUnfocused, FieldStyle.FocusedBorder)
    }

    @Test
    fun searchFieldIsWhiteWithGrayBorder() = runComposeUiTest {
        val f = Fixture()
        setContent { App(f.state) }
        waitForIdle()
        val search = onNodeWithTag("search-field").captureToImage()
        assertNotEquals(Color.Unspecified, search.fill())
        assertBorder(search, FieldStyle.UnfocusedBorder)
        onNodeWithTag("search-field").performClick()
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        val focused = onNodeWithTag("search-field").captureToImage()
        assertEquals(FieldStyle.Container, focused.fill())
        assertBorder(focused, FieldStyle.FocusedBorder)
    }

    @Test
    fun nameDialogIsWhiteAndShowsRedBorderOnError() = runComposeUiTest {
        var red: Color = Color.Unspecified
        setContent {
            MaterialTheme {
                red = MaterialTheme.colorScheme.error
                NewNameDialog("New project", { throw RepositoryException.BlankName() }, {}, "new-name")
            }
        }
        waitForIdle()
        val before = onNodeWithTag("new-name-field").captureToImage()
        assertBorder(before, FieldStyle.UnfocusedBorder)
        assertNotEquals(Color.Unspecified, red)
        onNodeWithTag("new-name-confirm").performClick()
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        val after = onNodeWithTag("new-name-field").captureToImage()
        assertBorder(after, red)
        assertNoBorder(after, FieldStyle.UnfocusedBorder)
    }
}
