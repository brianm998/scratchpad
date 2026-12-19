package scratchpad.shared.nav

import kotlinx.serialization.json.Json
import scratchpad.shared.db.ScratchPadDatabase

class NavStateRepository(private val db: ScratchPadDatabase) {
    private val json = Json { ignoreUnknownKeys = true }

    fun save(history: NavigationHistory) {
        db.transaction {
            db.navStateQueries.deleteNavEntries()
            history.entries.forEachIndexed { i, e ->
                db.navStateQueries.insertNavEntry(i.toLong(), json.encodeToString(NavEntry.serializer(), e))
            }
            db.navStateQueries.upsertNavPosition(history.position.toLong())
        }
    }

    fun load(): NavigationHistory {
        val entries = db.navStateQueries.selectNavEntries().executeAsList()
            .map { json.decodeFromString(NavEntry.serializer(), it.entry_json) }
        val pos = db.navStateQueries.selectNavPosition().executeAsOneOrNull()?.toInt() ?: (entries.size - 1)
        return NavigationHistory(entries, pos)
    }
}
