package uk.pixelinteractor.app.scout

object LoopGate {
    data class Item(val topic: String, val query: String, val portal: String, val google: Boolean)
    data class Request(
        val opener: String,
        val items: List<Item>,
        val news: Boolean,
        val entertainment: Boolean
    )

    private val shortCommands = setOf(
        "play", "pause", "resume", "volume up", "volume down", "next", "back", "go back",
        "stop", "sleep", "go to sleep", "wake up", "wake up dr watson", "more results", "help",
        "next track", "play playlist", "add to playlist", "back to research"
    )

    private val separators = listOf(" and also ", " as well as ", " then ", ";")

    fun isShortCommand(raw: String): Boolean {
        val text = normal(raw)
        if (text.matches(Regex("""\d+"""))) return true
        if (text in shortCommands) return true
        if (text.startsWith("play ") && text.contains("youtube")) return true
        if (text.startsWith("volume ")) return true
        return false
    }

    fun opener(raw: String): String? {
        val text = normal(raw)
        return when {
            text == "search" || text.startsWith("search ") -> "search"
            text == "curator" || text.startsWith("curator ") -> "curator"
            text == "news" || text.startsWith("news ") -> "news"
            text == "entertainment" || text.startsWith("entertainment ") -> "entertainment"
            else -> null
        }
    }

    fun accepts(raw: String, expected: Boolean, mediaPlaying: Boolean): Boolean {
        val text = raw.trim()
        if (text.isBlank()) return false
        if (isShortCommand(text)) return true
        if (mediaPlaying) return opener(text) != null
        if (expected) return true
        if (opener(text) != null) return true
        if (ScoutGate.hasQuoteMarker(text)) return true
        if (text.lowercase().startsWith("use ") || text.lowercase().startsWith("play ")) return true
        if (text.lowercase().startsWith("trust this site")) return true
        return false
    }

    fun parse(raw: String, expected: Boolean = false): Request? {
        val cleaned = LoopClean.clean(raw)
        val open = opener(cleaned) ?: if (expected) "search" else return null
        val body = stripOpener(cleaned, open)
        val topics = if (open == "curator") splitCurator(body) else listOf(body.ifBlank { cleaned })
        val items = topics.take(5).map { topic ->
            val portal = PortalGroups.choose(topic, news = open == "news", entertainment = open == "entertainment")
            Item(topic, portal.query, portal.name, portal.google)
        }
        return Request(open, items, open == "news", open == "entertainment")
    }

    fun spokenList(request: Request): String {
        val names = request.items.joinToString(", ") { it.topic }
        return when (request.opener) {
            "curator" -> "Searching ${request.items.size} items: $names."
            "news" -> "Searching news for $names."
            "entertainment" -> "Searching entertainment for $names."
            else -> "Searching for $names."
        }
    }

    private fun stripOpener(raw: String, opener: String): String {
        val text = raw.trim()
        val lower = text.lowercase()
        return if (lower.startsWith("$opener ")) text.substring(opener.length).trim() else if (lower == opener) "" else text
    }

    private fun splitCurator(body: String): List<String> {
        if (body.isBlank()) return emptyList()
        var parts = listOf(body)
        for (sep in separators) {
            parts = parts.flatMap { chunk ->
                if (sep == ";") chunk.split(";").map { it.trim() }.filter { it.isNotBlank() }
                else chunk.split(sep, ignoreCase = true).map { it.trim() }.filter { it.isNotBlank() }
            }
        }
        val expanded = mutableListOf<String>()
        for (part in parts) {
            val again = opener(part)
            if (again != null) expanded += stripOpener(part, again).ifBlank { part }
            else expanded += part
        }
        return expanded.ifEmpty { listOf(body) }
    }

    private fun normal(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
}
