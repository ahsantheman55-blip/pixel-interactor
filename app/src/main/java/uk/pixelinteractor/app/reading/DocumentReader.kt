package uk.pixelinteractor.app.reading

object DocumentReader {
    fun paragraphs(text: String): List<String> {
        return text.split(Regex("\\n+")).map { it.trim() }.filter { it.length > 20 }.ifEmpty { listOf(text.take(400)) }
    }

    fun map(title: String, text: String): String {
        val parts = paragraphs(text)
        if (parts.isEmpty()) return "I have no document map for $title yet."
        val headings = parts.filter { it.length < 80 }.take(6)
        val start = parts.first().take(140)
        val mid = parts.getOrNull(parts.size / 2)?.take(140).orEmpty()
        val end = parts.last().take(140)
        val head = if (headings.isNotEmpty()) "Short lines that may be headings: ${headings.joinToString("; ")}." else "I did not see short heading lines."
        return "Document map for $title. ${parts.size} readable parts. $head Beginning: $start Middle: $mid End: $end Say next one, skip this section, or follow this link."
    }

    fun narrativeChunk(text: String, index: Int): String {
        val parts = paragraphs(text)
        val safe = index.coerceIn(0, (parts.size - 1).coerceAtLeast(0))
        return parts.getOrElse(safe) { "That is the end of this document." }
    }
}
