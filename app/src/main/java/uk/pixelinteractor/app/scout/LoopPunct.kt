package uk.pixelinteractor.app.scout

object LoopPunct {
    fun spoken(raw: String): String {
        var text = raw.trim()
        text = text.replace(Regex("""(?i)\bfull[\s-]*stop\b"""), " full stop ")
        text = text.replace(Regex("""(?i)\bend[\s-]*all\b"""), " end all ")
        text = text.replace(Regex("[.!?,:]+"), " ")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun normal(raw: String): String =
        spoken(raw).lowercase().replace("'", "").replace("'", "").replace(Regex("[^a-z0-9; ]"), " ").replace(Regex("\\s+"), " ").trim()

    fun hasFullStop(raw: String): Boolean =
        Regex("""\bfull stop\b""").containsMatchIn(normal(raw))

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

    fun stripTerminators(raw: String): String {
        var text = spoken(raw)
        text = text.replace(Regex("""(?i)\bbe all and end all\b"""), " ")
        text = text.replace(Regex("""(?i)\bend all\b"""), " ")
        text = text.replace(Regex("""(?i)\bendall\b"""), " ")
        text = text.replace(Regex("""(?i)\band all$"""), " ")
        text = text.replace(Regex("""(?i)\bfull stop\b"""), " ")
        text = text.replace(Regex("""(?i)\bscratch that\b"""), " ")
        text = text.replace(Regex("""(?i)\bcancel request\b"""), " ")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun splitFullStops(raw: String): List<String> {
        val text = spoken(raw)
        return text.split(Regex("""(?i)\bfull stop\b""")).map { stripTerminators(it) }.map { it.trim() }.filter { it.isNotBlank() }
    }

    fun isHelloFullStop(raw: String): Boolean {
        val text = normal(raw)
        return text == "hello full stop" || text == "hello"
    }

    fun isResearchAsk(raw: String): Boolean {
        val text = stripTerminators(normal(raw))
        return text == "can we do some research" || text == "can we do research"
    }
}
