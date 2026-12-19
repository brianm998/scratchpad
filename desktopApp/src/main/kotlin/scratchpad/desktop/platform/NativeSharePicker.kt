package scratchpad.desktop.platform

/** Where the Share button sits in the window content, in points from the top-left corner. */
data class ShareAnchor(val x: Double, val y: Double, val width: Double, val height: Double, val contentHeight: Double)

/** A platform's native share sheet (macOS NSSharingServicePicker); absent elsewhere. */
interface NativeSharePicker {
    /** Shows the sheet with [text] and the files at [attachmentPaths]. Never throws. */
    fun show(text: String, attachmentPaths: List<String>, anchor: ShareAnchor?)

    companion object {
        /** The native picker for this OS, or null when there is none. */
        fun forCurrentOs(): NativeSharePicker? =
            if (System.getProperty("os.name").orEmpty().lowercase().contains("mac")) {
                try { scratchpad.desktop.platform.macos.MacSharePicker() } catch (e: Throwable) {
                    System.err.println("Native share unavailable: $e"); null
                }
            } else null
    }
}
