package uk.pixelinteractor.app.scout

object LoopPunct {
    fun spoken(raw: String): String {
        var text = raw.trim()
        text = text.replace('。', '.')
        text = text.replace(Regex("""(?i)\bfull[\s-]*stop\b"""), " full stop ")
        text = text.replace(Regex("""(?i)\bend[\s-]*all\b"""), " end all ")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun commandForm(raw: String): String {
        var text = spoken(raw)
        text = text.replace(Regex("[.!?,:]+"), " ")
        text = text.replace(Regex("""(?i)\bfull stop\b"""), " ")
        text = text.replace(Regex("""(?i)\bend all\b"""), " ")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun dictationForm(raw: String, treatStops: Boolean): String {
        var text = spoken(raw)
        if (treatStops) {
            text = text.replace(Regex("""\.(?=\s|$)"""), " full stop ")
            text = text.replace(Regex("""\?|!"""), " ")
            text = text.replace(Regex("""(?i)(?:\bfull stop\b[\s,]*)+"""), " full stop ")
        } else {
            text = text.replace(Regex("[.!?,:]+"), " ")
        }
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun normal(raw: String): String =
        spoken(raw).lowercase()
            .replace("'", "")
            .replace("'", "")
            .replace(Regex("[.!?,:]+"), " ")
            .replace(Regex("[^a-z0-9; ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun hasFullStop(raw: String): Boolean =
        Regex("""\bfull stop\b""").containsMatchIn(normal(dictationForm(raw, treatStops = true)))

    fun hasEndAll(raw: String): Boolean {
        val text = normal(raw)
        if (text.contains("be all and end all")) return false
        if (Regex("""\bend all\b""").containsMatchIn(text)) return true
        if (Regex("""\bendall\b""").containsMatchIn(text)) return true
        return Regex("""\band all$""").containsMatchIn(text)
    }

    fun isCancel(raw: String): Boolean {
        val text = normal(raw)
        return text == "scratch that" || text == "cancel request" ||
            text.endsWith(" scratch that") || text.endsWith(" cancel request")
    }

    fun isInterrupt(raw: String): Boolean {
        val text = normal(raw)
        return text in setOf("stop", "pause reading", "watson stop", "stop reading", "stop talking")
    }

    fun stripTerminators(raw: String): String {
        var text = dictationForm(raw, treatStops = true)
        text = text.replace(Regex("""(?i)\bbe all and end all\b"""), " ")
        text = text.replace(Regex("""(?i)\bend all\b"""), " ")
        text = text.replace(Regex("""(?i)\bendall\b"""), " ")
        text = text.replace(Regex("""(?i)\band all$"""), " ")
        text = text.replace(Regex("""(?i)\bfull stop\b"""), " ")
        text = text.replace(Regex("""(?i)\bscratch that\b"""), " ")
        text = text.replace(Regex("""(?i)\bcancel request\b"""), " ")
        text = text.replace(Regex("[.!?,:]+"), " ")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun parts(raw: String, treatStops: Boolean): List<String> {
        val text = dictationForm(raw, treatStops)
        if (text.isBlank()) return emptyList()
        val bits = mutableListOf<String>()
        val matcher = Regex("""(?i)(.+?)(?:\bfull stop\b|$)""").findAll(text)
        matcher.forEach { match ->
            val piece = match.groupValues[1].trim()
            val ended = match.value.contains("full stop", ignoreCase = true)
            if (piece.isNotBlank()) {
                bits += if (ended) "$piece full stop".trim() else piece
            }
        }
        return bits.ifEmpty { listOf(text) }
    }

    fun splitFullStops(raw: String): List<String> =
        parts(raw, treatStops = true).map { stripTerminators(it) }.filter { it.isNotBlank() }

    fun isHelloFullStop(raw: String): Boolean {
        val text = normal(raw)
        return text == "hello full stop" || text == "hello"
    }

    fun isResearchAsk(raw: String): Boolean {
        val text = stripTerminators(normal(raw))
        return text == "can we do some research" || text == "can we do research"
    }
}
