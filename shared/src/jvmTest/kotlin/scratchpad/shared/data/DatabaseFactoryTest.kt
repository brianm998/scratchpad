package scratchpad.shared.data

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DatabaseFactoryTest {
    private fun withTemp(block: (File) -> Unit) {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try { block(tmp) } finally { tmp.deleteRecursively() }
    }

    @Test fun freshFolderHasBuiltInStatuses() = withTemp { dir ->
        val db = DatabaseFactory.open(dir)
        assertTrue(File(dir, "scratchpad.db").exists())
        val names = db.statusQueries.selectAllStatuses().executeAsList()
        assertEquals(listOf("initial", "filed", "done"), names.map { it.name })
        assertTrue(names.all { it.built_in == 1L })
    }

    @Test fun reopenKeepsDataWithoutDuplicates() = withTemp { dir ->
        DatabaseFactory.open(dir)
        val db = DatabaseFactory.open(dir)
        assertEquals(3, db.statusQueries.selectAllStatuses().executeAsList().size)
    }
}
