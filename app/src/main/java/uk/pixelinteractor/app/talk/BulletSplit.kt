package uk.pixelinteractor.app.talk

object BulletSplit {
    private val words = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10
    )

    fun split(raw: String): List<String> {
        val pattern = Regex("""(?i)bullet point\s+(\d+|one|two|three|four|five|six|seven|eight|nine|ten)""")
        if (!pattern.containsMatchIn(raw)) return emptyList()
        val parts = mutableListOf<Pair<Int, String>>()
        val matches = pattern.findAll(raw).toList()
        matches.forEachIndexed { index, match ->
            val n = match.groupValues[1].toIntOrNull() ?: words[match.groupValues[1].lowercase()] ?: (index + 1)
            val start = match.range.last + 1
            val end = matches.getOrNull(index + 1)?.range?.first ?: raw.length
            val body = raw.substring(start, end).replace(Regex("""(?i)\bend all\b"""), " ").trim().trim(',', '.', ' ')
            if (body.isNotBlank()) parts += n to body
        }
        return parts.sortedBy { it.first }.map { "${it.first}. ${it.second}" }
    }

    fun numbered(raw: String): String {
        val parts = split(raw)
        return if (parts.isEmpty()) raw else parts.joinToString("\n")
    }
}
