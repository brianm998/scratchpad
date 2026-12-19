package scratchpad.shared.data

import java.io.File

/** Resolves and creates the folder holding the database and attachments. */
class DataDirectory(
    private val env: Map<String, String> = System.getenv(),
    private val osName: String = System.getProperty("os.name"),
    private val home: String = System.getProperty("user.home"),
) {
    fun resolve(): File {
        val override = env["SCRATCHPAD_HOME"]
        if (!override.isNullOrBlank()) return File(override)
        val os = osName.lowercase()
        return when {
            os.contains("mac") || os.contains("darwin") ->
                File(home, "Library/Application Support/ScratchPad")
            os.contains("win") -> {
                val appData = env["APPDATA"]?.takeIf { it.isNotBlank() }
                    ?: File(home, "AppData/Roaming").path
                File(appData, "ScratchPad")
            }
            else -> {
                val xdg = env["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() }
                    ?: File(home, ".local/share").path
                File(xdg, "scratchpad")
            }
        }
    }

    /** Resolves the folder and creates it and its `attachments` subfolder. */
    fun ensureCreated(): File {
        val dir = resolve()
        File(dir, "attachments").mkdirs()
        return dir
    }
}
