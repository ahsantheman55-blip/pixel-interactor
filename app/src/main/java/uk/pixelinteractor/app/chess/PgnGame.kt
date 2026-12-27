package uk.pixelinteractor.app.chess

data class PgnGame(
    val headers: Map<String, String>,
    val moves: List<String>,
    val raw: String
) {
    val white: String get() = headers["White"] ?: "White"
    val black: String get() = headers["Black"] ?: "Black"
    val result: String get() = headers["Result"] ?: "*"
    val event: String get() = headers["Event"] ?: ""
    val opening: String get() = headers["Opening"] ?: headers["ECO"] ?: ""
    val clocks: Boolean get() = raw.contains("%clk") || raw.contains("[%clk")
}

object PgnParser {
    fun parseMany(text: String): List<PgnGame> {
        val chunks = text.split(Regex("(?=\\[Event )")).map { it.trim() }.filter { it.startsWith("[") }
        return chunks.mapNotNull { parseOne(it) }
    }

    fun parseOne(text: String): PgnGame? {
        val headers = mutableMapOf<String, String>()
        Regex("""\[(\w+)\s+"([^"]*)"\]""").findAll(text).forEach {
            headers[it.groupValues[1]] = it.groupValues[2]
        }
        val body = text.replace(Regex("""\[[^\]]*\]"""), " ")
            .replace(Regex("""\{[^}]*\}"""), " ")
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""\$\d+"""), " ")
        val moves = body.split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.matches(Regex("""\d+\.+""")) && it !in setOf("1-0", "0-1", "1/2-1/2", "*") }
        if (moves.isEmpty() && headers.isEmpty()) return null
        return PgnGame(headers, moves, text)
    }
}
