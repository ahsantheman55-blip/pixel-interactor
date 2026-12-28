package uk.pixelinteractor.app.talk

object TalkCommands {
    enum class Kind {
        GO_TO, WEB_SEARCH, BACK, FORWARD, RELOAD,
        NEXT, PREVIOUS, AGAIN, HEADINGS, JUMP_HEADING,
        LINKS, MORE_LINKS, CLICK, FORM, TYPE, TYPE_INTO,
        CHOOSE, SELECT_FROM, TICK, UNTICK, CLEAR,
        PAGE_SEARCH, SUBMIT,
        SET_SLIDER, INCREASE, DECREASE,
        PAGE_VOLUME_UP, PAGE_VOLUME_DOWN, PLAY, PAUSE,
        VOLUME_UP, VOLUME_DOWN, SET_VOLUME,
        SAVE_THIS, SAVE_PAGE, REMEMBER, READ_NOTES, DELETE_NOTE,
        PICK, RESEARCH
    }

    data class Command(
        val kind: Kind,
        val argument: String = "",
        val target: String = "",
        val number: Int = 0
    )

    fun parse(raw: String): Command {
        val text = normalise(raw)
        if (text.isBlank()) return Command(Kind.RESEARCH, "")
        when (text) {
            "go back", "back" -> return Command(Kind.BACK)
            "go forward", "forward" -> return Command(Kind.FORWARD)
            "reload", "refresh" -> return Command(Kind.RELOAD)
            "next", "more", "keep reading" -> return Command(Kind.NEXT)
            "previous" -> return Command(Kind.PREVIOUS)
            "again", "read again" -> return Command(Kind.AGAIN)
            "headings", "list headings" -> return Command(Kind.HEADINGS)
            "links", "list links" -> return Command(Kind.LINKS)
            "more links", "next links" -> return Command(Kind.MORE_LINKS)
            "what's on the form", "whats on the form", "what is on the form", "list controls" ->
                return Command(Kind.FORM)
            "submit", "submit the form" -> return Command(Kind.SUBMIT)
            "page volume up" -> return Command(Kind.PAGE_VOLUME_UP)
            "page volume down" -> return Command(Kind.PAGE_VOLUME_DOWN)
            "play" -> return Command(Kind.PLAY)
            "pause" -> return Command(Kind.PAUSE)
            "volume up" -> return Command(Kind.VOLUME_UP)
            "volume down" -> return Command(Kind.VOLUME_DOWN)
            "save this", "save that" -> return Command(Kind.SAVE_THIS)
            "save this page" -> return Command(Kind.SAVE_PAGE)
            "read my notes", "read my saved notes" -> return Command(Kind.READ_NOTES)
            "delete my last note" -> return Command(Kind.DELETE_NOTE)
        }
        Regex("""^(?:go to|open|visit)\s+(.+)$""").find(text)?.let {
            return Command(Kind.GO_TO, it.groupValues[1])
        }
        Regex("""^search the web for\s+(.+)$""").find(text)?.let {
            return Command(Kind.WEB_SEARCH, it.groupValues[1])
        }
        Regex("""^(?:click|follow|press)\s+(.+)$""").find(text)?.let {
            return Command(Kind.CLICK, it.groupValues[1])
        }
        Regex("""^type\s+(.+)\s+into\s+(.+)$""").find(text)?.let {
            return Command(Kind.TYPE_INTO, it.groupValues[1], it.groupValues[2])
        }
        Regex("""^type\s+(.+)$""").find(text)?.let {
            return Command(Kind.TYPE, it.groupValues[1])
        }
        Regex("""^select\s+(.+)\s+from\s+(.+)$""").find(text)?.let {
            return Command(Kind.SELECT_FROM, it.groupValues[1], it.groupValues[2])
        }
        Regex("""^choose\s+(.+)$""").find(text)?.let {
            return Command(Kind.CHOOSE, it.groupValues[1])
        }
        Regex("""^tick\s+(.+)$""").find(text)?.let { return Command(Kind.TICK, it.groupValues[1]) }
        Regex("""^untick\s+(.+)$""").find(text)?.let { return Command(Kind.UNTICK, it.groupValues[1]) }
        Regex("""^clear\s+(.+)$""").find(text)?.let { return Command(Kind.CLEAR, it.groupValues[1]) }
        Regex("""^(?:search this page for|search here for)\s+(.+)$""").find(text)?.let {
            return Command(Kind.PAGE_SEARCH, it.groupValues[1])
        }
        Regex("""^set volume to\s+(\d+)$""").find(text)?.let {
            return Command(Kind.SET_VOLUME, number = it.groupValues[1].toInt())
        }
        Regex("""^set\s+(.+)\s+to\s+(\d+)\s*(?:percent|%)?$""").find(text)?.let {
            return Command(Kind.SET_SLIDER, it.groupValues[1], number = it.groupValues[2].toInt())
        }
        Regex("""^increase\s+(.+)$""").find(text)?.let { return Command(Kind.INCREASE, it.groupValues[1]) }
        Regex("""^decrease\s+(.+)$""").find(text)?.let { return Command(Kind.DECREASE, it.groupValues[1]) }
        Regex("""^remember that\s+(.+)$""").find(text)?.let { return Command(Kind.REMEMBER, it.groupValues[1]) }
        Regex("""^(?:heading|jump to heading|go to heading)\s+(\d+)$""").find(text)?.let {
            return Command(Kind.JUMP_HEADING, number = it.groupValues[1].toInt())
        }
        pickNumber(text)?.let { return Command(Kind.PICK, number = it) }
        return Command(Kind.RESEARCH, raw.trim())
    }

    fun spokenAddress(raw: String): String {
        var text = raw.lowercase().trim()
        text = text.replace(Regex("""\bdot\b"""), ".")
        text = text.replace(Regex("""\s*\.\s*"""), ".")
        text = text.replace(" ", "")
        return text.removePrefix("https://").removePrefix("http://").trim('.')
    }

    fun looksLikeDomain(raw: String): Boolean {
        return spokenAddress(raw).matches(Regex("""[a-z0-9-]+(\.[a-z0-9-]+)+(/[\w./?=&%-]*)?"""))
    }

    fun domainUrl(raw: String): String = "https://${spokenAddress(raw)}"

    fun normalise(raw: String): String {
        return raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^a-z0-9.% ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun pickNumber(text: String): Int? {
        if (text.matches(Regex("""\d+"""))) return text.toIntOrNull()
        val words = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
            "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5
        )
        words[text]?.let { return it }
        Regex("""^(?:number|open|read)\s+(\d+|one|two|three|four|five)$""").find(text)?.let {
            val token = it.groupValues[1]
            return token.toIntOrNull() ?: words[token]
        }
        Regex("""^(?:the\s+)?(first|second|third|fourth|fifth)(?:\s+one)?$""").find(text)?.let {
            return words[it.groupValues[1]]
        }
        return null
    }
}
