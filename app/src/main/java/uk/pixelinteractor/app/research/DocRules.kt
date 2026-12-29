package uk.pixelinteractor.app.research

object DocRules {
    fun themes(text: String): Set<String> =
        FolderStore.tokens(text).filter { it.length > 4 }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }.take(12).toSet()

    fun compare(left: String, right: String, theme: String = ""): String {
        val a = themes(left)
        val b = themes(right)
        val shared = a.intersect(b)
        val onlyLeft = a - b
        val onlyRight = b - a
        val passages = if (theme.isBlank()) "" else {
            val hits = (passagesAbout(left, theme) + passagesAbout(right, theme)).take(3)
            if (hits.isEmpty()) " I found no passage about $theme." else " Passages about $theme: ${hits.joinToString(" ")}"
        }
        return "They share ${shared.take(6).joinToString(", ").ifBlank { "little" }}. Only the first covers ${onlyLeft.take(5).joinToString(", ").ifBlank { "nothing extra" }}. Only the second covers ${onlyRight.take(5).joinToString(", ").ifBlank { "nothing extra" }}.$passages For a deeper reading, say take this to Claude or take this to Grok."
    }

    fun passagesAbout(text: String, theme: String): List<String> {
        val needle = theme.lowercase()
        return text.split(Regex("(?<=[.!?])\\s+")).filter { it.lowercase().contains(needle) }.map { it.trim() }.filter { it.isNotBlank() }
    }

    fun agree(left: String, right: String, point: String): String {
        val a = passagesAbout(left, point)
        val b = passagesAbout(right, point)
        return if (a.isNotEmpty() && b.isNotEmpty()) "Both documents mention $point."
        else "They do not both cover $point."
    }

    fun disagree(left: String, right: String, point: String): String {
        val a = passagesAbout(left, point).joinToString(" ").lowercase()
        val b = passagesAbout(right, point).joinToString(" ").lowercase()
        val leftNeg = listOf("not", "never", "no ").any { a.contains(it) }
        val rightNeg = listOf("not", "never", "no ").any { b.contains(it) }
        return if (a.isNotBlank() && b.isNotBlank() && leftNeg != rightNeg) "They disagree on $point."
        else "I cannot see a clear disagreement on $point."
    }

    fun sharedSources(left: String, right: String): List<String> {
        val links = { text: String -> Regex("""https?://\S+""").findAll(text).map { it.value.trimEnd('.', ',', ')') }.toSet() }
        return links(left).intersect(links(right)).toList()
    }

    fun joinChapters(parts: List<Pair<String, String>>): String {
        return parts.mapIndexed { index, (source, text) ->
            "Chapter ${index + 1}. From $source.\n${text.trim()}"
        }.joinToString("\n\n")
    }

    fun chapterSource(joined: String, chapter: Int): String {
        val match = Regex("""Chapter $chapter\. From ([^.]+)\.""").find(joined)
        return match?.groupValues?.get(1) ?: "I cannot tell where that chapter came from."
    }

    fun removeSection(text: String, topic: String): String {
        val needle = topic.lowercase()
        return text.split(Regex("\n{2,}")).filterNot { it.lowercase().contains(needle) }.joinToString("\n\n")
    }
}
