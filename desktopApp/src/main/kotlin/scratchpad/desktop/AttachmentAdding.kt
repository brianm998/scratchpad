package scratchpad.desktop

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import scratchpad.shared.attach.AttachmentStore
import scratchpad.shared.model.RepositoryException
import java.io.File
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException

/** One dropped file that could not be attached: the file's name and a short plain reason. */
data class AttachmentFailure(val itemId: Long, val fileName: String, val reason: String)

/** Adds dropped files to an item and publishes the ones that failed, for the UI to show once. */
class AttachmentAdding(private val store: AttachmentStore?, private val scope: CoroutineScope) {
    private val _failures = MutableStateFlow<List<AttachmentFailure>>(emptyList())

    /** Failures not yet shown; the UI calls [consume] once it has shown them. */
    val failures: StateFlow<List<AttachmentFailure>> = _failures.asStateFlow()

    /** Copies the files off the UI thread, carrying on past any that fail. */
    fun add(itemId: Long, paths: List<String>) {
        val store = store ?: return
        scope.launch(Dispatchers.IO) {
            val failed = mutableListOf<AttachmentFailure>()
            for (p in paths) {
                try {
                    store.add(itemId, p)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed += AttachmentFailure(itemId, File(p).name.ifEmpty { p }, reasonFor(e))
                }
            }
            if (failed.isNotEmpty()) _failures.value = _failures.value + failed
        }
    }

    /** Removes and returns the pending failures for [itemId]. */
    fun consume(itemId: Long): List<AttachmentFailure> {
        while (true) {
            val current = _failures.value
            val mine = current.filter { it.itemId == itemId }
            if (mine.isEmpty()) return emptyList()
            if (_failures.compareAndSet(current, current - mine.toSet())) return mine
        }
    }

    companion object {
        fun reasonFor(e: Throwable): String = when (e) {
            is RepositoryException.IsFolder -> "folders can't be attached"
            is RepositoryException.FileMissing, is NoSuchFileException -> "file not found"
            is AccessDeniedException, is SecurityException -> "file can't be read"
            else -> e.message?.takeIf { it.isNotBlank() } ?: e::class.simpleName ?: "unknown error"
        }

        /** `Couldn't attach a.txt: file not found`; several failures become one message. */
        fun message(failures: List<AttachmentFailure>): String =
            failures.joinToString("\n") { "Couldn't attach ${it.fileName}: ${it.reason}" }
    }
}
