package uk.pixelinteractor.app.scout

object PlaylistName {
    fun clean(raw: String): String {
        var text = LoopPunct.commandForm(raw).trim()
        text = text.replace(Regex("""(?i)^(my|the)\s+"""), "")
        text = text.replace(Regex("""(?i)\s+playlist$"""), "")
        text = text.replace(Regex("""(?i)^(my|the)\s+"""), "")
        return text.trim()
    }

    fun number(raw: String): Int? {
        val token = LoopPunct.normal(raw)
        token.toIntOrNull()?.let { return it }
        return words[token]
    }

    private val words = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5
    )
}
