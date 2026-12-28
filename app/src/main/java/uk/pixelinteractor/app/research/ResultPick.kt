package uk.pixelinteractor.app.research

object ResultPick {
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
        val number = Regex("""(?:number|open|play|read|choose)?\s*(\d+)""").find(text)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: wordNumber(text)
        if (number != null && number in 1..size) return number - 1
        return null
    }

    private fun wordNumber(text: String): Int? {
        val words = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
            "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10
        )
        val token = text.removePrefix("number ").removePrefix("open ").removePrefix("play ").trim()
        return words[token]
    }
}
