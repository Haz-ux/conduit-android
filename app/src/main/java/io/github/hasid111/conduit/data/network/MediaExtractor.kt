package io.github.hasid111.conduit.data.network

data class ExtractedMedia(
    val cleanedText: String,
    val imagePaths: List<String>,
    val filePaths: List<String>,
)

data class SearchSnippetPart(
    val text: String,
    val highlighted: Boolean,
)

/**
 * Extracts `@image:<path>`, `@file:<path>`, and `MEDIA:<path>` references from Hermes messages,
 * and parses `>>>match<<<` highlight markers from `/api/sessions/search` snippets.
 */
object MediaExtractor {

    private val LEADING_IMAGE_REGEX = Regex("""^@image:(.+)$""")
    private val LEADING_FILE_REGEX = Regex("""^@file:(.+)$""")
    private val MEDIA_LINE_REGEX = Regex("""^\s*MEDIA:(.+?)\s*$""")
    private val MEDIA_LINK_REGEX = Regex("""!\[[^\]]*]\(MEDIA:([^)]+)\)""")
    private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic")
    private val SNIPPET_HIGHLIGHT_REGEX = Regex(">>> (.*?) <<<")

    private val PATH_TRAVERSAL_REGEX = Regex("(\\.\\.|/|\\\\)")
    private val NULL_BYTE_REGEX = Regex("\\p{Cc}")

    fun extract(rawText: String): ExtractedMedia {
        if (rawText.isBlank()) return ExtractedMedia("", emptyList(), emptyList())

        val images = mutableListOf<String>()
        val files = mutableListOf<String>()
        val keptLines = mutableListOf<String>()

        for (line in rawText.lines()) {
            val trimmed = line.trim()
            val imgMatch = LEADING_IMAGE_REGEX.matchEntire(trimmed)
            if (imgMatch != null) {
                unquotePath(imgMatch.groupValues[1])?.let { images += it }
                continue
            }
            val fileMatch = LEADING_FILE_REGEX.matchEntire(trimmed)
            if (fileMatch != null) {
                val p = unquotePath(fileMatch.groupValues[1]) ?: continue
                if (isImagePath(p)) images += p else files += p
                continue
            }
            val mediaLine = MEDIA_LINE_REGEX.matchEntire(line)
            if (mediaLine != null) {
                val p = unquotePath(mediaLine.groupValues[1]) ?: continue
                if (isImagePath(p)) images += p else files += p
                continue
            }

            var cleanedLine = line
            MEDIA_LINK_REGEX.findAll(line).forEach { match ->
                unquotePath(match.groupValues[1])?.let { p ->
                    if (isImagePath(p)) images += p else files += p
                }
            }
            cleanedLine = MEDIA_LINK_REGEX.replace(cleanedLine, "")
            keptLines += cleanedLine
        }

        return ExtractedMedia(
            cleanedText = keptLines.joinToString("\n").trim(),
            imagePaths = images.distinct(),
            filePaths = files.distinct(),
        )
    }

    fun parseSearchSnippet(snippet: String): List<SearchSnippetPart> {
        if (snippet.isEmpty()) return emptyList()
        val parts = mutableListOf<SearchSnippetPart>()
        var cursor = 0
        SNIPPET_HIGHLIGHT_REGEX.findAll(snippet).forEach { match ->
            if (match.range.first > cursor) {
                parts += SearchSnippetPart(snippet.substring(cursor, match.range.first), highlighted = false)
            }
            parts += SearchSnippetPart(match.groupValues[1], highlighted = true)
            cursor = match.range.last + 1
        }
        if (cursor < snippet.length) {
            parts += SearchSnippetPart(snippet.substring(cursor), highlighted = false)
        }
        return parts
    }

    private fun isImagePath(path: String): Boolean {
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in IMAGE_EXTENSIONS
    }

    private fun unquotePath(raw: String): String? {
        val trimmed = raw.trim()
        val unquoted = if ((trimmed.startsWith("\"") && trimmed.endsWith("\"")) ||
            (trimmed.startsWith("'") && trimmed.endsWith("'"))
        ) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
        // Reject path traversal, absolute paths, null bytes, and Windows drive letters.
        if (unquoted.isBlank()) return null
        if (PATH_TRAVERSAL_REGEX.containsMatchIn(unquoted)) return null
        if (NULL_BYTE_REGEX.containsMatchIn(unquoted)) return null
        if (unquoted.startsWith("/") || unquoted.startsWith("\\")) return null
        if (unquoted.matches(Regex("^[a-zA-Z]:[/\\\\]"))) return null
        return unquoted
    }
}
