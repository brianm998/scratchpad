package scratchpad.shared.nav

import kotlinx.serialization.Serializable
import scratchpad.shared.model.Priority

enum class Screen { LIST, EDIT, SEARCH, SETTINGS }

enum class FocusedField { TITLE, BODY }

@Serializable
data class NavFilter(val statusIds: Set<Long> = emptySet(), val priorities: Set<Priority> = emptySet())

@Serializable
data class NavSearch(val text: String = "", val scope: String = "", val hasAttachments: Boolean = false)

@Serializable
data class NavEntry(
    val screen: Screen,
    val projectIds: List<Long> = emptyList(),
    val itemId: Long? = null,
    val filter: NavFilter = NavFilter(),
    val search: NavSearch? = null,
    val scrollIndex: Int = 0,
    val scrollOffset: Int = 0,
    val focusedField: FocusedField? = null,
    val cursorStart: Int = 0,
    val cursorEnd: Int = 0,
)
