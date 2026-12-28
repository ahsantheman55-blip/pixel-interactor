package uk.pixelinteractor.app.research

object ResultPick {
    private val words = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10
    )
    private val ordinals = mapOf(
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5,
        "sixth" to 6, "seventh" to 7, "eighth" to 8, "ninth" to 9, "tenth" to 10
    )

    fun index(raw: String, size: Int, lastMentioned: Int = 0): Int? {
        if (size <= 0) return null
        val text = raw.lowercase()
            .replace("'", "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text in setOf("that one", "this one", "open that", "open it", "that")) {
            return lastMentioned.coerceIn(0, size - 1)
        }
        val number = wholePick(text) ?: return null
        if (number in 1..size) return number - 1
        return null
    }

    fun isWholePick(raw: String): Boolean {
        val text = raw.lowercase()
            .replace("'", "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text in setOf("that one", "this one", "open that", "open it", "that")) return true
        return wholePick(text) != null
    }

    private fun wholePick(text: String): Int? {
        if (text.matches(Regex("""\d+"""))) return text.toIntOrNull()
        words[text]?.let { return it }
        ordinals[text]?.let { return it }
        val prefixed = Regex("""^(?:number|open|play|read|choose)\s+(\d+|one|two|three|four|five|six|seven|eight|nine|ten)$""")
            .find(text)
        if (prefixed != null) {
            val token = prefixed.groupValues[1]
            return token.toIntOrNull() ?: words[token]
        }
        val ordinal = Regex("""^(?:the\s+)?(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth)(?:\s+one)?$""")
            .find(text)
        if (ordinal != null) return ordinals[ordinal.groupValues[1]]
        return null
    }
}
