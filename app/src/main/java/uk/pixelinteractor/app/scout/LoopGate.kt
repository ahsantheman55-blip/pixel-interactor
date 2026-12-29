package uk.pixelinteractor.app.scout

object LoopGate {
    data class Item(val topic: String, val portal: String, val domains: List<String>, val restricted: Boolean)
    data class Request(
        val opener: String,
        val items: List<Item>,
        val news: Boolean,
        val entertainment: Boolean
    )

    private val shortCommands = setOf(
        "play", "pause", "resume", "volume up", "volume down", "next", "back", "go back", "previous",
        "stop", "sleep", "go to sleep", "wake up", "wake up dr watson", "more results", "help",
        "next track", "play playlist", "add to playlist", "back to research", "links", "headings",
        "louder", "quieter", "try again", "use google", "use mojeek"
    )

    private val numberWords = setOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "first", "second", "third", "fourth", "fifth"
    )

    private val separators = listOf(" and also ", " as well as ", " then ", ";")

    fun isShortCommand(raw: String): Boolean {
        val text = normal(raw)
        if (text.matches(Regex("""\d+"""))) return true
        if (text in numberWords) return true
        if (text.matches(Regex("""(?:number|result|option)\s+(?:\d+|${numberWords.joinToString("|")})"""))) return true
        if (text in shortCommands) return true
        if (text.startsWith("go to ") || text.startsWith("open ") || text.startsWith("use ")) return true
        if (text.startsWith("play ") && text.contains("youtube")) return true
        if (text.startsWith("volume ")) return true
        return false
    }

    fun opener(raw: String): String? {
        val text = stripLead(normal(raw))
        return when {
            text == "search" || text.startsWith("search ") -> "search"
            text == "curator" || text.startsWith("curator ") || text == "curate" || text.startsWith("curate ") || text.startsWith("curate a ") -> "curator"
            text == "news" || text.startsWith("news ") -> "news"
            text == "entertainment" || text.startsWith("entertainment ") || text == "entertain" || text.startsWith("entertain ") -> "entertainment"
            else -> null
        }
    }

    fun accepts(raw: String, expected: Boolean, mediaPlaying: Boolean, resultsOpen: Boolean = false): Boolean {
        val text = raw.trim()
        if (text.isBlank()) return false
        if (isShortCommand(text)) return true
        if (mediaPlaying) return opener(text) != null || playlistCommand(text) || text.lowercase().startsWith("find ")
        if (resultsOpen && text.split(Regex("\\s+")).size <= 4) return true
        if (expected) return true
        if (opener(text) != null) return true
        if (ScoutGate.hasQuoteMarker(text) || exactPhrase(text) != null) return true
        if (text.lowercase().startsWith("use ") || text.lowercase().startsWith("play ")) return true
        if (text.lowercase().startsWith("trust this site")) return true
        if (text.lowercase() == "try again") return true
        if (playlistCommand(text)) return true
        if (text.lowercase().startsWith("find ") && text.lowercase().contains("youtube")) return true
        if (ScoutRouter.isFamilyCommand(text) || ScoutEngines.named(text) != null) return true
        if (ScoutGate.matchedTrigger(text) != null) return true
        return false
    }

    fun playlistCommand(raw: String): Boolean {
        val lower = raw.lowercase().trim()
        return lower.startsWith("create a new playlist called ") ||
            lower.startsWith("create playlist ") ||
            lower.startsWith("add this to ") ||
            lower.startsWith("put this in ") ||
            lower.startsWith("add to ") ||
            lower == "add to playlist" ||
            lower == "list my playlists" ||
            lower.startsWith("play my ") ||
            lower.startsWith("open my ") ||
            lower.startsWith("play playlist") ||
            lower.startsWith("remove this from ") ||
            lower.startsWith("what's in my ") ||
            lower.startsWith("whats in my ") ||
            Regex("""^add\s+\d+\s+to\s+""").containsMatchIn(lower)
    }

    fun parse(raw: String, expected: Boolean = false): Request? {
        val cleaned = LoopClean.clean(raw)
        if (isShortCommand(cleaned)) return null
        val open = opener(cleaned) ?: if (expected) "search" else return null
        var body = stripOpenerKeep(cleaned, open)
        exactPhrase(cleaned)?.let { body = "\"$it\"" }
        if (open == "news" && body.isBlank()) body = "top news"
        val topics = if (open == "curator") splitCurator(body) else listOf(body.ifBlank { cleaned })
        val items = topics.filter { it.isNotBlank() }.take(5).map { topic ->
            val portal = PortalGroups.choose(topic, news = open == "news", entertainment = open == "entertainment")
            Item(topic, portal.name, portal.domains, portal.restricted)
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

    fun exactPhrase(raw: String): String? {
        val match = Regex("""(?i)\bexact phrase\s+(.+?)\s+end phrase\b""").find(raw) ?: return null
        return match.groupValues[1].trim().ifBlank { null }
    }

    private fun stripLead(text: String): String {
        var out = text
        val leads = listOf("watson", "please", "um", "uh", "ok", "okay")
        var changed = true
        while (changed) {
            changed = false
            for (lead in leads) {
                if (out.startsWith("$lead ")) {
                    out = out.removePrefix(lead).trim()
                    changed = true
                }
            }
        }
        return out
    }

    private fun stripOpenerKeep(raw: String, opener: String): String {
        var text = raw.trim()
        val leads = listOf("watson,", "watson", "please")
        for (lead in leads) {
            if (text.lowercase().startsWith("$lead ")) text = text.substring(lead.length).trim()
        }
        val aliases = when (opener) {
            "curator" -> listOf("curator", "curate a", "curate")
            "entertainment" -> listOf("entertainment", "entertain")
            else -> listOf(opener)
        }
        for (alias in aliases.sortedByDescending { it.length }) {
            if (text.equals(alias, true)) return ""
            if (text.lowercase().startsWith("$alias ")) return text.substring(alias.length).trim()
        }
        return text
    }

    private fun stripOpener(raw: String, opener: String): String {
        val text = stripLead(normal(raw))
        val aliases = when (opener) {
            "curator" -> listOf("curator", "curate a", "curate")
            "entertainment" -> listOf("entertainment", "entertain")
            else -> listOf(opener)
        }
        for (alias in aliases.sortedByDescending { it.length }) {
            if (text == alias) return ""
            if (text.startsWith("$alias ")) return text.removePrefix(alias).trim()
        }
        return raw.trim()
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
        return parts.ifEmpty { listOf(body) }
    }

    private fun normal(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
}
