package scratchpad.shared.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import scratchpad.shared.db.ScratchPadDatabase
import java.io.File
import java.util.Properties

object DatabaseFactory {
    const val FILE_NAME = "scratchpad.db"

    /** Opens (creating or migrating as needed) the database in [dataDir]. */
    fun open(dataDir: File): ScratchPadDatabase {
        dataDir.mkdirs()
        File(dataDir, "attachments").mkdirs()
        val props = Properties().apply { setProperty("foreign_keys", "true") }
        val driver = JdbcSqliteDriver("jdbc:sqlite:${File(dataDir, FILE_NAME).absolutePath}", props)
        migrate(driver)
        return ScratchPadDatabase(driver)
    }

    private fun migrate(driver: SqlDriver) {
        val current = driver.executeQuery(
            null, "PRAGMA user_version", { c ->
                QueryResult.Value(if (c.next().value) c.getLong(0) ?: 0L else 0L)
            }, 0,
        ).value
        val target = ScratchPadDatabase.Schema.version
        if (current == 0L) {
            ScratchPadDatabase.Schema.create(driver)
            seedStatuses(driver)
        } else if (current < target) {
            ScratchPadDatabase.Schema.migrate(driver, current, target)
        }
        if (current != target) driver.execute(null, "PRAGMA user_version = $target", 0)
    }

    private fun seedStatuses(driver: SqlDriver) {
        listOf("initial", "filed", "done").forEachIndexed { i, name ->
            driver.execute(
                null,
                "INSERT OR IGNORE INTO status (name, built_in, sort_order) VALUES ('$name', 1, $i)",
                0,
            )
        }
    }
}
