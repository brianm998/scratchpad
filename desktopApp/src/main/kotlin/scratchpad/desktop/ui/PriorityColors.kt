package scratchpad.desktop.ui

import androidx.compose.ui.graphics.Color
import scratchpad.shared.model.Priority

/** Fixed colours for the priority bar of an item row. */
object PriorityColors {
    val low = Color(0xFF9E9E9E)
    val normal = Color(0xFF42A5F5)
    val high = Color(0xFFFFA726)
    val urgent = Color(0xFFE53935)

    fun of(priority: Priority): Color = when (priority) {
        Priority.LOW -> low
        Priority.NORMAL -> normal
        Priority.HIGH -> high
        Priority.URGENT -> urgent
    }
}
