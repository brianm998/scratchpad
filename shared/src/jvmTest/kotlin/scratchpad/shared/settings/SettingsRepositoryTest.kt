package scratchpad.shared.settings

import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.model.RepositoryException
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SettingsRepositoryTest {
    private fun withDb(block: (scratchpad.shared.db.ScratchPadDatabase) -> Unit) {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try {
            block(DatabaseFactory.open(tmp))
        } finally { tmp.deleteRecursively() }
    }

    @Test fun modeDefaultsToNativeAndPersists() {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try {
            val db = DatabaseFactory.open(tmp)
            assertEquals(EditingMode.NATIVE, SettingsRepository(db).editingMode())
            SettingsRepository(db).setEditingMode(EditingMode.VI)
            assertEquals(EditingMode.VI, SettingsRepository(db).editingMode())
            SettingsRepository(db).setEditingMode(EditingMode.EMACS)
            assertEquals(EditingMode.EMACS, SettingsRepository(db).editingMode())
        } finally { tmp.deleteRecursively() }
    }

    @Test fun fontFamilyAndSizeDefaultAndPersist() {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try {
            val db = DatabaseFactory.open(tmp)
            val s = SettingsRepository(db)
            assertEquals("", s.fontFamily())
            assertEquals(14, s.fontSize())
            s.setFontFamily("Menlo")
            s.setFontSize(20)
            val db2 = DatabaseFactory.open(tmp)
            assertEquals("Menlo", SettingsRepository(db2).fontFamily())
            assertEquals(20, SettingsRepository(db2).fontSize())
        } finally { tmp.deleteRecursively() }
    }

    @Test fun fontSizeGarbageAndOutOfRange() = withDb { db ->
        val s = SettingsRepository(db)
        db.settingQueries.upsertSetting(SettingsRepository.KEY_FONT_SIZE, "abc")
        assertEquals(14, s.fontSize())
        db.settingQueries.upsertSetting(SettingsRepository.KEY_FONT_SIZE, "2")
        assertEquals(8, s.fontSize())
        db.settingQueries.upsertSetting(SettingsRepository.KEY_FONT_SIZE, "500")
        assertEquals(48, s.fontSize())
        s.setFontSize(1000)
        assertEquals(48, s.fontSize())
    }

    @Test fun fontSizeStepsAndClamps() {
        assertEquals(15, FontSize.bigger(14))
        assertEquals(13, FontSize.smaller(14))
        assertEquals(48, FontSize.bigger(48))
        assertEquals(8, FontSize.smaller(8))
        assertEquals(14, FontSize.reset())
        assertEquals(8, FontSize.clamp(-3))
        assertEquals(48, FontSize.clamp(99))
    }

    @Test fun builtInsCannotBeRenamedOrDeleted() = withDb { db ->
        val repo = StatusRepository(db)
        val done = repo.doneStatus()
        assertFailsWith<RepositoryException.BuiltIn> { repo.rename(done.id, "finished") }
        assertFailsWith<RepositoryException.BuiltIn> { repo.delete(done.id) }
        assertEquals("done", repo.get(done.id)!!.name)
    }

    @Test fun renameAndDuplicateNames() = withDb { db ->
        val repo = StatusRepository(db)
        val a = repo.add("review")
        repo.add("blocked")
        assertEquals("waiting", repo.rename(a.id, " waiting ").name)
        assertFailsWith<RepositoryException.DuplicateName> { repo.rename(a.id, "blocked") }
        assertFailsWith<RepositoryException.DuplicateName> { repo.rename(a.id, "done") }
        assertFailsWith<RepositoryException.DuplicateName> { repo.add("blocked") }
        assertFailsWith<RepositoryException.BlankName> { repo.rename(a.id, " ") }
    }

    @Test fun deleteWithReassignmentMovesItems() = withDb { db ->
        val repo = StatusRepository(db)
        val items = ItemRepository(db)
        val p = ProjectRepository(db).create("P")
        val custom = repo.add("review")
        val item = items.create(p.id)
        items.update(item.id, "t", "", p.id, custom.id, item.priority)
        assertEquals(1L, repo.usageCount(custom.id))
        assertFailsWith<RepositoryException.InUse> { repo.delete(custom.id) }
        val filed = repo.list().first { it.name == "filed" }
        repo.delete(custom.id, filed.id)
        assertNull(repo.get(custom.id))
        assertEquals(filed.id, items.get(item.id)!!.statusId)
        val unused = repo.add("tmp")
        repo.delete(unused.id)
        assertNull(repo.get(unused.id))
    }

    @Test fun defaultTrailingCommentDefaultsToMasonPromptAndPersists() = withDb { db ->
        val settings = SettingsRepository(db)
        assertEquals(SettingsRepository.DEFAULT_TRAILING_COMMENT, settings.defaultTrailingComment())
        settings.setDefaultTrailingComment("custom")
        assertEquals("custom", SettingsRepository(db).defaultTrailingComment())
        settings.setDefaultTrailingComment("")
        assertEquals("", SettingsRepository(db).defaultTrailingComment())
    }

    @Test fun projectTrailingCommentIsStoredPerProject() = withDb { db ->
        val projects = ProjectRepository(db)
        val a = projects.create("a", "plan it")
        val b = projects.create("b")
        assertEquals("plan it", projects.get(a.id)!!.trailingComment)
        assertNull(projects.get(b.id)!!.trailingComment)
        projects.setTrailingComment(b.id, "")
        assertEquals("", projects.get(b.id)!!.trailingComment)
        projects.setTrailingComment(b.id, null)
        assertNull(projects.get(b.id)!!.trailingComment)
        projects.setTrailingComment(b.id, "other")
        assertEquals("other", projects.list().first { it.project.id == b.id }.project.trailingComment)
        assertEquals("plan it", projects.get(a.id)!!.trailingComment)
    }
}
