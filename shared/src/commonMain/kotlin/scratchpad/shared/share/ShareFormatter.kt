package scratchpad.shared.share

/** Pure helpers behind the Share menu: the mailto URI and the Markdown file name. */
object ShareFormatter {
    /** Longest body (in characters) put into a mailto URI; mail clients cap URL length. */
    const val MAX_BODY_CHARS = 1800
    const val TRUNCATION_NOTE = "\n\n[…truncated]"

    private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
    private const val MAX_NAME_CHARS = 80

    /**
     * `mailto:?subject=<title>&body=<copyText>`, RFC 6068 percent-encoded as UTF-8
     * (`%20` for spaces, CRLF line breaks). A body over [MAX_BODY_CHARS] is cut
     * (never inside a surrogate pair) and a truncation note is appended.
     */
    fun mailtoUri(title: String, copyText: String): String {
        val subject = title.replace(Regex("\\s*[\r\n]+\\s*"), " ").trim()
        var body = copyText.replace("\r\n", "\n").replace('\r', '\n')
        if (body.length > MAX_BODY_CHARS) {
            var end = MAX_BODY_CHARS
            if (body[end - 1].isHighSurrogate()) end--
            body = body.substring(0, end).trimEnd() + TRUNCATION_NOTE
        }
        body = body.replace("\n", "\r\n")
        return "mailto:?subject=${encode(subject)}&body=${encode(body)}"
    }

    /** A safe `<title>.md` file name: no path or reserved characters, at most 80 title characters. */
    fun markdownFileName(title: String): String {
        val cleaned = buildString {
            for (c in title) append(if (c.isISOControl() || c in "\\/:*?\"<>|") ' ' else c)
        }.replace(Regex("\\s+"), " ").trim()
        var base = if (cleaned.length > MAX_NAME_CHARS) {
            val end = if (cleaned[MAX_NAME_CHARS - 1].isHighSurrogate()) MAX_NAME_CHARS - 1 else MAX_NAME_CHARS
            cleaned.substring(0, end)
        } else cleaned
        base = base.trim().trimStart('.').trimEnd('.', ' ')
        if (base.isEmpty()) base = "Untitled"
        return "$base.md"
    }

    private fun encode(s: String): String {
        val sb = StringBuilder()
        for (b in s.encodeToByteArray()) {
            val v = b.toInt() and 0xFF
            if (v < 128 && UNRESERVED.indexOf(v.toChar()) >= 0) sb.append(v.toChar())
            else sb.append('%').append("0123456789ABCDEF"[v shr 4]).append("0123456789ABCDEF"[v and 15])
        }
        return sb.toString()
    }
}
