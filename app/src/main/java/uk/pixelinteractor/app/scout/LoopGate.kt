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
        "stop", "sleep", "go to sleep", "wake up", "wake up watson", "wake up dr watson", "more results", "help",
        "next track", "play playlist", "add to playlist", "back to research", "links", "headings",
        "louder", "quieter", "try again", "use google", "use mojeek", "read", "keep reading", "again",
        "pause reading", "carry on", "save this", "save this page", "read my notes", "delete my last note",
        "join next pages", "gather today's research", "gather todays research", "share today's research",
        "share todays research", "list my playlists", "keep", "next round", "on this site",
        "read related words", "read my portfolio", "i'm moving on", "im moving on", "leave lengthy mode",
        "finish lengthy", "pdf only", "make it exact", "scratch that", "cancel request", "hello watson",
        "submit request", "discard request"
    )

    private val numberWords = setOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "first", "second", "third", "fourth", "fifth"
    )

    fun isShortCommand(raw: String): Boolean {
        val text = LoopPunct.normal(raw)
        if (text.matches(Regex("""\d+"""))) return true
        if (text in numberWords) return true
        if (text.matches(Regex("""(?:number|result|option|open)\s+(?:\d+|${numberWords.joinToString("|")})"""))) return true
        if (text in shortCommands) return true
        if (text.startsWith("go to ") || text.startsWith("open ") || text.startsWith("use ")) return true
        if (text.startsWith("play ") && text.contains("youtube")) return true
        if (text.startsWith("volume ")) return true
        if (text.startsWith("keep ")) return true
        if (text.startsWith("use ")) return true
        if (text.startsWith("click ")) return true
        if (text.startsWith("go to heading ")) return true
        return false
    }

    fun isCommandPhrase(raw: String): Boolean {
        val text = LoopPunct.normal(raw)
        if (isShortCommand(text)) return true
        if (playlistCommand(text)) return true
        if (text.startsWith("find ") && text.contains("youtube")) return true
        if (text.startsWith("play ") && text.contains("youtube")) return true
        if (text.startsWith("create a new playlist called ") || text.startsWith("create playlist ")) return true
        if (text.startsWith("add this to ") || text.startsWith("put this in ") || text.startsWith("add ")) return true
        if (text.startsWith("what's in my ") || text.startsWith("whats in my ")) return true
        if (text.startsWith("remove this from ")) return true
        if (text.startsWith("remember that")) return true
        if (text.startsWith("go to heading ")) return true
        if (LoopPunct.isHelloFullStop(raw) || LoopPunct.isResearchAsk(raw)) return true
        if (SearchQuery.isStandaloneOperator(raw) || SearchQuery.isImmediateRefine(raw)) return true
        return false
    }

    fun opener(raw: String): String? {
        val text = stripLead(LoopPunct.normal(raw).replace(Regex("""\bfull stop\b"""), " ").replace(Regex("""\bend all\b"""), " ").replace(Regex("\\s+"), " ").trim())
        val body = when {
            text.startsWith("short ") -> text.removePrefix("short ").trim()
            text.startsWith("lengthy ") -> text.removePrefix("lengthy ").trim()
            text == "short" || text == "lengthy" -> "search"
            else -> text
        }
        return when {
            body == "search" || body.startsWith("search ") -> "search"
            body == "curator" || body.startsWith("curator ") || body == "curate" || body.startsWith("curate ") || body.startsWith("curate a ") -> "curator"
            body == "news" || body.startsWith("news ") -> "news"
            body == "entertainment" || body.startsWith("entertainment ") || body == "entertain" || body.startsWith("entertain ") -> "entertainment"
            else -> null
        }
    }

    fun accepts(raw: String, expected: Boolean, mediaPlaying: Boolean, resultsOpen: Boolean = false): Boolean {
        val text = raw.trim()
        if (text.isBlank()) return false
        if (isShortCommand(text) || isCommandPhrase(text)) return true
        if (mediaPlaying) return opener(text) != null || playlistCommand(text) || text.lowercase().startsWith("find ")
        if (resultsOpen && text.split(Regex("\\s+")).size <= 4) return true
        if (expected) return true
        if (opener(text) != null) return true
        if (LoopPunct.normal(text).startsWith("short ") || LoopPunct.normal(text).startsWith("lengthy ")) return true
        if (ScoutGate.hasQuoteMarker(text) || exactPhrase(text) != null) return true
        if (text.lowercase().startsWith("use ") || text.lowercase().startsWith("play ")) return true
        if (text.lowercase() == "try again") return true
        if (playlistCommand(text)) return true
        if (text.lowercase().startsWith("find ") && text.lowercase().contains("youtube")) return true
        if (ScoutRouter.isFamilyCommand(text) || ScoutEngines.named(text) != null) return true
        if (ScoutGate.matchedTrigger(text) != null) return true
        if (LoopPunct.hasEndAll(text) || LoopPunct.hasFullStop(text) || LoopPunct.isCancel(text)) return true
        val extra = LoopPunct.normal(text)
        if (extra.startsWith("ask ") || extra.startsWith("watson command ") || extra.startsWith("question starts ")) return true
        if (uk.pixelinteractor.app.talk.AskRoute.isAsk(text)) return true
        if (extra in setOf(
                "bring this back", "next ai", "back to watson", "phone navigation", "end phone navigation",
                "curation mode", "what have i got", "follow that lead", "next lead", "whats left to check",
                "another go", "wrap this up", "list my folders", "whats here", "resources", "buy this",
                "open this in the youtube app", "turn the pause pulse on", "turn the pause pulse off",
                "yes please", "no thanks", "send question now", "cancel question now", "repeat what i said"
            )
        ) return true
        if (extra.startsWith("take this to ") || extra.startsWith("check this with ") || extra.startsWith("moving on to ")) return true
        if (extra.startsWith("can we carry on with ") || extra.startsWith("go to website ")) return true
        if (extra.startsWith("show my boxes by ") || extra.startsWith("compare ") || extra.startsWith("follow lead ")) return true
        return false
    }

    fun playlistCommand(raw: String): Boolean {
        val lower = LoopPunct.normal(raw)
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
            Regex("""^add\s+(\d+|one|two|three|four|five|six|seven|eight|nine|ten)\s+to\s+""").containsMatchIn(lower)
    }

    fun parse(raw: String, expected: Boolean = false): Request? {
        val cleaned = LoopClean.clean(LoopPunct.stripTerminators(raw))
        if (isShortCommand(cleaned)) return null
        val open = opener(cleaned) ?: if (expected) "search" else return null
        var body = stripOpenerKeep(cleaned, open)
        exactPhrase(cleaned)?.let { body = "\"$it\"" }
        if (open == "news" && body.isBlank()) body = "top news"
        val topics = if (open == "curator") splitCurator(raw) else listOf(body.ifBlank { cleaned })
        val items = topics.filter { it.isNotBlank() }.take(5).map { topic ->
            val portal = PortalGroups.subjectOf(topic, news = open == "news", entertainment = open == "entertainment")
            Item(topic, portal, emptyList(), false)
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

    fun splitCurator(raw: String): List<String> {
        var body = LoopPunct.spoken(raw)
        body = body.replace(Regex("""(?i)^(short|lengthy)\s+"""), "")
        body = body.replace(Regex("""(?i)^(curator|curate a|curate)\s*"""), "")
        body = LoopPunct.stripTerminators(body.replace(Regex("""(?i)\bfull stop\b"""), " | "))
        val parts = body.split(Regex("""(?i)\s+then\s+|\s*\|\s*|;""")).map { it.trim() }.filter { it.isNotBlank() }
        return parts.ifEmpty { listOf(body) }.take(5)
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
        text = text.replace(Regex("""(?i)^(short|lengthy)\s+"""), "")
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
}
