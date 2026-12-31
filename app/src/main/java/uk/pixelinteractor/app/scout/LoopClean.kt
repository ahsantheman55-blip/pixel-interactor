package uk.pixelinteractor.app.scout

object LoopClean {
    private val fillers = setOf("um", "uh", "er", "ah", "hmm", "mm", "mumble", "you know")

    fun clean(raw: String): String {
        val words = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val out = mutableListOf<String>()
        for (word in words) {
            val bare = word.lowercase().trim(',', '.', '!', '?', ':')
            if (bare in fillers) continue
            if (out.isNotEmpty() && out.last().equals(word, true)) continue
            out += word
        }
        return out.joinToString(" ").trim()
    }

    fun isMumble(raw: String): Boolean {
        val cleaned = clean(raw)
        if (cleaned.isBlank()) return raw.isNotBlank() || raw.isBlank()
        val words = cleaned.lowercase().replace(Regex("[^a-z0-9 ]"), " ").split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.isEmpty() || words.all { it in fillers || it.length <= 1 }
    }

    fun pickAlternative(options: List<String>): String {
        if (options.isEmpty()) return ""
        val ranked = options.map { it.trim() }.filter { it.isNotBlank() }
        val literal = ranked.firstOrNull { candidate ->
            Regex("""(?i)\bfull stop\b""").containsMatchIn(candidate) ||
                Regex("""(?i)\bend all\b""").containsMatchIn(candidate) ||
                LoopPunct.isCancel(candidate)
        }
        if (literal != null) return literal
        ranked.firstOrNull { uk.pixelinteractor.app.talk.AskRoute.mentionsAi(it) }?.let { return it }
        return ranked.firstOrNull { candidate ->
            LoopGate.isShortCommand(candidate) ||
                LoopGate.opener(candidate) != null ||
                LoopGate.isCommandPhrase(candidate) ||
                LoopPunct.hasEndAll(candidate) ||
                LoopPunct.hasFullStop(candidate) ||
                ScoutGate.hasQuoteMarker(candidate) ||
                ScoutGate.matchedTrigger(candidate) != null
        } ?: ranked.firstOrNull().orEmpty()
    }
}
