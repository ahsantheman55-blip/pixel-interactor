package uk.pixelinteractor.app.research

object NanoActions {
    data class Parsed(val action: String, val argument: String, val spoken: String)

    private val pattern = Regex("""\[ACTION:(WIKI|YOUTUBE|RETURN_ARTICLE|READ_MORE)(?::([^\]]+))?\]""", RegexOption.IGNORE_CASE)

    fun parse(reply: String): Parsed? {
        val match = pattern.find(reply) ?: return null
        val action = match.groupValues[1].uppercase()
        val argument = match.groupValues.getOrNull(2).orEmpty().trim()
        val spoken = reply.replace(match.value, " ").replace(Regex("\\s+"), " ").trim()
        return Parsed(action, argument, spoken)
    }
}
