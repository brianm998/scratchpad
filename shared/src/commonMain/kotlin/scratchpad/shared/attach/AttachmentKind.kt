package scratchpad.shared.attach

/** Coarse attachment type, used to pick an icon. */
enum class AttachmentKind {
    IMAGE, VIDEO, PDF, TEXT, AUDIO, ARCHIVE, GENERIC;

    companion object {
        private val archiveMimes = setOf(
            "application/zip", "application/x-zip-compressed", "application/x-tar", "application/gzip",
            "application/x-gzip", "application/x-7z-compressed", "application/x-rar-compressed",
            "application/vnd.rar", "application/x-bzip2", "application/x-xz",
        )
        private val archiveExts = setOf("zip", "tar", "gz", "tgz", "bz2", "xz", "7z", "rar", "tar.gz", "tar.bz2", "tar.xz")
        private val compoundArchiveExts = archiveExts.filter { it.startsWith("tar.") }.toSet()
        private val extKinds: Map<String, AttachmentKind> = buildMap {
            listOf("png", "jpg", "jpeg", "gif", "bmp", "webp", "heic", "svg", "tif", "tiff").forEach { put(it, IMAGE) }
            listOf("mp4", "mov", "m4v", "avi", "mkv", "webm", "wmv").forEach { put(it, VIDEO) }
            put("pdf", PDF)
            listOf("txt", "md", "markdown", "log", "csv", "json", "xml", "yaml", "yml", "rtf").forEach { put(it, TEXT) }
            listOf("mp3", "wav", "m4a", "aac", "flac", "ogg", "aiff").forEach { put(it, AUDIO) }
            archiveExts.forEach { put(it, ARCHIVE) }
        }

        /**
         * The extension of [fileName]; lower case, no dot. Only the compound archive
         * forms the archive table knows (`tar.gz`, `tar.bz2`, `tar.xz`) are returned
         * as `tar.*`; every other name gives its plain last extension, so
         * `backup.tar.txt` is `txt` and `notes.tar.pdf` is `pdf`.
         */
        fun extension(fileName: String): String {
            val lower = fileName.substringAfterLast('/').substringAfterLast('\\').lowercase()
            if (!lower.contains('.')) return ""
            val ext = lower.substringAfterLast('.')
            if (lower.substringBeforeLast('.').endsWith(".tar") && "tar.$ext" in compoundArchiveExts) {
                return "tar.$ext"
            }
            return ext
        }

        fun fromMime(mime: String?): AttachmentKind {
            val m = mime?.substringBefore(';')?.trim()?.lowercase() ?: return GENERIC
            return when {
                m.startsWith("image/") -> IMAGE
                m.startsWith("video/") -> VIDEO
                m.startsWith("audio/") -> AUDIO
                m == "application/pdf" -> PDF
                m.startsWith("text/") -> TEXT
                m in archiveMimes -> ARCHIVE
                else -> GENERIC
            }
        }

        fun fromExtension(ext: String): AttachmentKind = extKinds[ext.trimStart('.').lowercase()] ?: GENERIC

        fun fromFileName(fileName: String): AttachmentKind = fromExtension(extension(fileName))

        /** The extensions [fromExtension] knows; [mimeByExtension] must cover all of them. */
        val knownExtensions: Set<String> get() = extKinds.keys

        /** Mime type first, then the file extension. */
        fun classify(mime: String?, fileName: String): AttachmentKind =
            fromMime(mime).takeIf { it != GENERIC } ?: fromFileName(fileName)

        /** Mime types for common extensions, used when the platform cannot tell. */
        val mimeByExtension: Map<String, String> = mapOf(
            "png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif",
            "webp" to "image/webp", "bmp" to "image/bmp", "svg" to "image/svg+xml", "heic" to "image/heic",
            "tif" to "image/tiff", "tiff" to "image/tiff",
            "mp4" to "video/mp4", "mov" to "video/quicktime", "m4v" to "video/x-m4v", "avi" to "video/x-msvideo",
            "mkv" to "video/x-matroska", "webm" to "video/webm", "wmv" to "video/x-ms-wmv",
            "pdf" to "application/pdf",
            "txt" to "text/plain", "md" to "text/markdown", "markdown" to "text/markdown", "csv" to "text/csv",
            "log" to "text/plain", "json" to "application/json", "xml" to "application/xml",
            "yaml" to "text/yaml", "yml" to "text/yaml", "rtf" to "application/rtf",
            "mp3" to "audio/mpeg", "wav" to "audio/wav", "m4a" to "audio/mp4", "aac" to "audio/aac",
            "flac" to "audio/flac", "ogg" to "audio/ogg", "aiff" to "audio/aiff",
            "zip" to "application/zip", "tar" to "application/x-tar", "gz" to "application/gzip",
            "tgz" to "application/gzip", "tar.gz" to "application/gzip", "7z" to "application/x-7z-compressed",
            "rar" to "application/vnd.rar",
            "bz2" to "application/x-bzip2", "tar.bz2" to "application/x-bzip2",
            "xz" to "application/x-xz", "tar.xz" to "application/x-xz",
        )
    }
}
