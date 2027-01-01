package scratchpad.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The notice a copy publishes when it left images out of the clipboard, for
 * the UI to show once. A copy that put every image on the clipboard (or had
 * no images at all) publishes nothing.
 */
class CopyNotice {
    private val _message = MutableStateFlow<String?>(null)

    /** The notice not yet shown, or null; the UI calls [consume] once it has shown it. */
    val message: StateFlow<String?> = _message.asStateFlow()

    /** Publishes the notice for [copied] of [totalImages] images copied; nothing when none was left behind. */
    fun publish(copied: Int, totalImages: Int) {
        _message.value = if (copied < totalImages) messageFor(copied, totalImages) else null
    }

    /** Clears the pending notice. */
    fun consume() {
        _message.value = null
    }

    companion object {
        /** `Copied with 1 of 2 images. The text has the path of the other.` */
        fun messageFor(copied: Int, totalImages: Int): String =
            "Copied with $copied of $totalImages images. The text has the path of the other."
    }
}