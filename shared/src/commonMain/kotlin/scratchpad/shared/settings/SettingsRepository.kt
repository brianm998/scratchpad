package scratchpad.shared.settings

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import scratchpad.shared.db.ScratchPadDatabase

/** How text fields interpret keystrokes. */
enum class EditingMode { NATIVE, EMACS, VI }

class SettingsRepository(private val db: ScratchPadDatabase) {
    private val q get() = db.settingQueries

    private fun parse(v: String?): EditingMode =
        EditingMode.entries.firstOrNull { it.name == v } ?: EditingMode.NATIVE

    fun editingMode(): EditingMode = parse(q.selectSetting(KEY_EDITING_MODE).executeAsOneOrNull())

    fun setEditingMode(mode: EditingMode) {
        q.upsertSetting(KEY_EDITING_MODE, mode.name)
    }

    fun observeEditingMode(): Flow<EditingMode> =
        q.selectSetting(KEY_EDITING_MODE).asFlow().mapToOneOrNull(Dispatchers.Default).map { parse(it) }

    /** The trailing comment given to each new project; blank means none. */
    fun defaultTrailingComment(): String =
        q.selectSetting(KEY_DEFAULT_TRAILING_COMMENT).executeAsOneOrNull() ?: DEFAULT_TRAILING_COMMENT

    fun setDefaultTrailingComment(text: String) {
        q.upsertSetting(KEY_DEFAULT_TRAILING_COMMENT, text)
    }

    private fun parseSize(v: String?): Int =
        v?.trim()?.toIntOrNull()?.let { FontSize.clamp(it) } ?: FontSize.DEFAULT

    /** The font family name; empty means the platform default. */
    fun fontFamily(): String = q.selectSetting(KEY_FONT_FAMILY).executeAsOneOrNull() ?: ""

    fun setFontFamily(family: String) {
        q.upsertSetting(KEY_FONT_FAMILY, family)
    }

    fun observeFontFamily(): Flow<String> =
        q.selectSetting(KEY_FONT_FAMILY).asFlow().mapToOneOrNull(Dispatchers.Default).map { it ?: "" }

    /** The body font size in sp, always within [FontSize.MIN]..[FontSize.MAX]. */
    fun fontSize(): Int = parseSize(q.selectSetting(KEY_FONT_SIZE).executeAsOneOrNull())

    fun setFontSize(size: Int) {
        q.upsertSetting(KEY_FONT_SIZE, FontSize.clamp(size).toString())
    }

    fun observeFontSize(): Flow<Int> =
        q.selectSetting(KEY_FONT_SIZE).asFlow().mapToOneOrNull(Dispatchers.Default).map { parseSize(it) }

    companion object {
        const val KEY_FONT_FAMILY = "font_family"
        const val KEY_FONT_SIZE = "font_size"
        const val KEY_DEFAULT_TRAILING_COMMENT = "default_trailing_comment"

        /** Used until the user changes it: asks for a plan to review, then mason tickets. */
        const val DEFAULT_TRAILING_COMMENT =
            "come up with a plan for me to review that implements this, and I will " +
                "approve/dismiss/modify each item and then you will file mason tickets for the approved items."

        const val KEY_EDITING_MODE = "editing_mode"
    }
}
