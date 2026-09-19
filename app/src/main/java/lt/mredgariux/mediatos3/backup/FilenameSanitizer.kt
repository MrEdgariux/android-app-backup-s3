package lt.mredgariux.mediatos3.backup

object FilenameSanitizer {
    private const val MAX_LENGTH = 180

    fun sanitize(filename: String): String {
        val safe = filename
            .replace(Regex("[\\u0000-\\u001f\\u007f\\\\/:*?\"<>|]"), "_")
            .replace(Regex("_+"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .ifBlank { "media" }
        if (safe.length <= MAX_LENGTH) return safe

        val extensionStart = safe.lastIndexOf('.').takeIf { it in 1 until safe.lastIndex } ?: -1
        if (extensionStart < 0) return safe.take(MAX_LENGTH)
        val extension = safe.substring(extensionStart).take(20)
        return safe.take(MAX_LENGTH - extension.length) + extension
    }
}
