package scratchpad.shared.attach

object FileNames {
    private val illegal = Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]")
    private val reserved = setOf(
        "CON", "PRN", "AUX", "NUL", "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    /**
     * Makes [name] a safe file name on Windows, macOS and Linux. Never returns blank.
     * Never ends in a space or a dot, and never exceeds [maxLength].
     */
    fun sanitize(name: String, maxLength: Int = 120): String {
        var s = name.replace(illegal, "_").trim().trimEnd('.', ' ')
        if (s.isEmpty()) s = "file"
        if (s.substringBefore('.').uppercase() in reserved) s = "_$s"
        if (s.length > maxLength) {
            val ext = s.substringAfterLast('.', "").takeIf { it.length in 1..10 }?.let { ".$it" } ?: ""
            val keep = (maxLength - ext.length).coerceAtLeast(1)
            val stem = s.take(keep).trimEnd('.', ' ')
            s = ((stem.ifEmpty { "f" }) + ext).take(maxLength.coerceAtLeast(1))
        }
        return s
    }
}
