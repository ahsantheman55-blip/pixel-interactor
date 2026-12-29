package uk.pixelinteractor.app.talk

object TalkCommands {
    enum class Kind {
        GO_TO, WEB_SEARCH, BACK, FORWARD, RELOAD,
        NEXT, PREVIOUS, AGAIN, HEADINGS, JUMP_HEADING,
        LINKS, MORE_LINKS, CLICK, FORM, TYPE, TYPE_INTO,
        CHOOSE, SELECT_FROM, TICK, UNTICK, CLEAR,
        PAGE_SEARCH, SUBMIT,
        SET_SLIDER, INCREASE, DECREASE,
        PAGE_VOLUME_UP, PAGE_VOLUME_DOWN, PAGE_VOLUME_SET, PLAY, PAUSE,
        VOLUME_UP, VOLUME_DOWN, SET_VOLUME, MUTE,
        SAVE_THIS, SAVE_PAGE, REMEMBER, READ_NOTES, DELETE_NOTE,
        PICK, STOP, HELP, RESEARCH, MORE_RESULTS, NEW_SEARCH, SCOUT_TROUBLE
    }

    data class Command(
        val kind: Kind,
        val argument: String = "",
        val target: String = "",
        val number: Int = 0,
        val percent: Boolean = false
    )

    fun parse(raw: String): Command {
        val stripped = stripLeadIns(raw)
        val text = normalise(stripped.trimEnd('.', '!', '?'))
        if (text.isBlank()) return Command(Kind.RESEARCH, "")
        when (text) {
            "go back", "back", "go back a page" -> return Command(Kind.BACK)
            "go forward", "forward" -> return Command(Kind.FORWARD)
            "reload", "refresh" -> return Command(Kind.RELOAD)
            "next", "more", "keep reading", "continue", "read", "read this page", "scroll down" -> return Command(Kind.NEXT)
            "previous", "scroll up" -> return Command(Kind.PREVIOUS)
            "again", "read again" -> return Command(Kind.AGAIN)
            "headings", "list headings" -> return Command(Kind.HEADINGS)
            "links", "list links", "show links", "what links", "what can i click" -> return Command(Kind.LINKS)
            "more links", "next links", "next page of links" -> return Command(Kind.MORE_LINKS)
            "what's on the form", "whats on the form", "what is on the form", "what is on this form",
            "list controls", "show the form", "form", "fields" -> return Command(Kind.FORM)
            "submit", "submit the form" -> return Command(Kind.SUBMIT)
            "page volume up", "turn the page volume up" -> return Command(Kind.PAGE_VOLUME_UP)
            "page volume down", "turn the page volume down" -> return Command(Kind.PAGE_VOLUME_DOWN)
            "play" -> return Command(Kind.PLAY)
            "pause" -> return Command(Kind.PAUSE)
            "volume up", "turn the volume up", "turn up the volume", "louder",
            "increase volume", "raise the volume", "raise volume" -> return Command(Kind.VOLUME_UP)
            "volume down", "turn the volume down", "turn down the volume", "quieter",
            "decrease volume", "lower the volume", "lower volume" -> return Command(Kind.VOLUME_DOWN)
            "mute" -> return Command(Kind.MUTE)
            "stop" -> return Command(Kind.STOP)
            "help", "what can i say" -> return Command(Kind.HELP)
            "more results", "hear more" -> return Command(Kind.MORE_RESULTS)
            "new search" -> return Command(Kind.NEW_SEARCH)
            "things are going wrong", "that's not right", "thats not right" -> return Command(Kind.SCOUT_TROUBLE)
            "save this", "save that", "save it" -> return Command(Kind.SAVE_THIS)
            "save this page", "save page", "save the page" -> return Command(Kind.SAVE_PAGE)
            "read my notes", "read my saved notes", "my notes", "notes", "read notes" -> return Command(Kind.READ_NOTES)
            "delete my last note" -> return Command(Kind.DELETE_NOTE)
        }

        Regex("""^new search\s+(.+)$""").find(text)?.let {
            return Command(Kind.NEW_SEARCH, it.groupValues[1])
        }
        headingPick(text)?.let { return Command(Kind.JUMP_HEADING, number = it) }
        pickNumber(text)?.let { return Command(Kind.PICK, number = it) }

        Regex("""^page volume\s+(\d+)\s*(percent|%)?$""").find(text)?.let {
            return Command(Kind.PAGE_VOLUME_SET, number = it.groupValues[1].toInt(), percent = true)
        }
        Regex("""^(?:set the volume to|set volume to|volume)\s+(\d+)\s*(percent|%)?$""").find(text)?.let {
            return Command(Kind.SET_VOLUME, number = it.groupValues[1].toInt(), percent = it.groupValues[2].isNotBlank())
        }
        Regex("""^(?:go to|open|visit|take me to|go on)\s+(.+)$""").find(text)?.let {
            return Command(Kind.GO_TO, cleanGoTarget(it.groupValues[1]))
        }
        Regex("""^search the web for\s+(.+)$""").find(text)?.let {
            return Command(Kind.WEB_SEARCH, it.groupValues[1])
        }
        Regex("""^(?:click|follow|press|tap)(?:\s+on)?\s+(.+)$""").find(text)?.let {
            return Command(Kind.CLICK, cleanTarget(it.groupValues[1]))
        }
        typeInto(stripped.trimEnd('.', '!', '?'))?.let { return it }
        Regex("""(?i)^type\s+(.+)$""").find(stripped.trim().trimEnd('.', '!', '?'))?.let {
            return Command(Kind.TYPE, it.groupValues[1].trim())
        }
        Regex("""^select\s+(.+)\s+from\s+(.+)$""").find(text)?.let {
            return Command(Kind.SELECT_FROM, cleanTarget(it.groupValues[1]), cleanTarget(it.groupValues[2]))
        }
        Regex("""^set\s+(.+)\s+to\s+(\d+)\s*(?:percent|%)?$""").find(text)?.let {
            return Command(Kind.SET_SLIDER, cleanTarget(it.groupValues[1]), number = it.groupValues[2].toInt())
        }
        Regex("""^set\s+(.+)\s+to\s+(.+)$""").find(text)?.let {
            return Command(Kind.SELECT_FROM, cleanTarget(it.groupValues[2]), cleanTarget(it.groupValues[1]))
        }
        Regex("""^(?:choose|select)\s+(.+)$""").find(text)?.let {
            return Command(Kind.CHOOSE, cleanTarget(it.groupValues[1]))
        }
        Regex("""^(?:tick|check|turn on|switch on|enable)\s+(.+)$""").find(text)?.let {
            return Command(Kind.TICK, cleanTarget(it.groupValues[1]))
        }
        Regex("""^(?:untick|uncheck|turn off|switch off|disable)\s+(.+)$""").find(text)?.let {
            return Command(Kind.UNTICK, cleanTarget(it.groupValues[1]))
        }
        Regex("""^clear(?:\s+the)?\s+(.+)$""").find(text)?.let { return Command(Kind.CLEAR, cleanTarget(it.groupValues[1])) }
        Regex("""^(?:search this page for|search here for|search this site for)\s+(.+)$""").find(text)?.let {
            return Command(Kind.PAGE_SEARCH, it.groupValues[1])
        }
        Regex("""^increase\s+(.+)$""").find(text)?.let { return Command(Kind.INCREASE, cleanTarget(it.groupValues[1])) }
        Regex("""^decrease\s+(.+)$""").find(text)?.let { return Command(Kind.DECREASE, cleanTarget(it.groupValues[1])) }
        rememberNote(stripped)?.let { return Command(Kind.REMEMBER, it) }
        return Command(Kind.RESEARCH, stripped.ifBlank { raw.trim() })
    }

    fun stripLeadIns(raw: String): String {
        var text = raw.trim()
        val leads = listOf(
            "watson", "can you", "could you", "please", "i want to", "i'd like to", "i would like to",
            "id like to", "tell me about", "i'd like", "i would like", "id like", "i need", "tell me", "let's", "lets", "now"
        )
        var changed = true
        while (changed) {
            changed = false
            val lower = text.lowercase().trimEnd('.', '!', '?')
            for (lead in leads) {
                if (lower == lead) return ""
                if (lower.startsWith("$lead ")) {
                    text = text.substring(lead.length).trim().trimStart(',', ' ')
                    changed = true
                    break
                }
            }
        }
        val withoutStop = text.trimEnd('.', '!', '?')
        if (withoutStop.lowercase().endsWith(" please")) {
            text = withoutStop.dropLast(7).trim()
        }
        return text.trim()
    }

    fun scoutFallback(raw: String, pageOpen: Boolean, listOpen: Boolean): String? {
        val command = parse(raw)
        if (command.kind == Kind.PICK && !listOpen) return stripLeadIns(raw).ifBlank { raw.trim() }
        if (pageOpen) return null
        val pageAction = command.kind in setOf(
            Kind.CLICK, Kind.TYPE, Kind.TYPE_INTO, Kind.CHOOSE, Kind.SELECT_FROM, Kind.SET_SLIDER,
            Kind.TICK, Kind.UNTICK, Kind.CLEAR, Kind.PAGE_SEARCH, Kind.INCREASE, Kind.DECREASE
        )
        if (!pageAction) return null
        val cleaned = stripLeadIns(raw).ifBlank { raw.trim() }
        if (command.kind == Kind.PAGE_SEARCH) return command.argument.ifBlank { cleaned }
        if (command.kind == Kind.TICK && cleaned.lowercase().startsWith("check ")) {
            return cleaned.substring(6).trim().ifBlank { cleaned }
        }
        return cleaned
    }

    fun cleanTarget(raw: String): String {
        var text = raw.trim()
        if (text.lowercase().startsWith("the ")) text = text.substring(4).trim()
        val tails = listOf(" button", " link", " box", " field")
        var changed = true
        while (changed) {
            changed = false
            val lower = text.lowercase()
            for (tail in tails) {
                if (lower.endsWith(tail)) {
                    text = text.dropLast(tail.length).trim()
                    changed = true
                }
            }
        }
        return text
    }

    fun cleanGoTarget(raw: String): String {
        var text = cleanTarget(raw)
        val lower = text.lowercase()
        if (lower.endsWith(" website")) text = text.dropLast(8).trim()
        else if (lower.endsWith(" site")) text = text.dropLast(5).trim()
        return text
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
            .replace(Regex("[^a-z0-9.%@ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun typeInto(stripped: String): Command? {
        val patterns = listOf(
            Regex("""(?i)^type\s+(.+)\s+into\s+(.+)$"""),
            Regex("""(?i)^type\s+(.+)\s+in(?:to)?\s+the\s+(.+)\s+box$"""),
            Regex("""(?i)^write\s+(.+)\s+into\s+(.+)$"""),
            Regex("""(?i)^write\s+(.+)\s+in(?:to)?\s+the\s+(.+)\s+box$"""),
            Regex("""(?i)^enter\s+(.+)\s+into\s+(.+)$"""),
            Regex("""(?i)^fill in\s+(.+)\s+with\s+(.+)$""")
        )
        for (pattern in patterns) {
            val match = pattern.find(stripped.trim()) ?: continue
            return if (pattern.pattern.contains("fill in")) {
                Command(Kind.TYPE_INTO, match.groupValues[2].trim(), cleanTarget(match.groupValues[1]))
            } else {
                Command(Kind.TYPE_INTO, match.groupValues[1].trim(), cleanTarget(match.groupValues[2]))
            }
        }
        return null
    }

    private fun rememberNote(stripped: String): String? {
        val match = Regex("""(?i)^(?:remember that|remember|save note)\s+(.+)$""").find(stripped.trim()) ?: return null
        return match.groupValues[1].trim()
    }

    private fun headingPick(text: String): Int? {
        val match = Regex("""^(?:go to heading|heading|jump to heading)\s+(.+)$""").find(text) ?: return null
        return tokenNumber(match.groupValues[1].removePrefix("the ").removeSuffix(" one").trim())
    }

    private fun pickNumber(text: String): Int? {
        if (text.matches(Regex("""\d+"""))) return text.toIntOrNull()
        tokenNumber(text)?.let { return it }
        val words = numberWords()
        val token = words.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        val match = Regex(
            """^(?:open|click|link|read|go to|choose|number|result|option|select|tap|item)\s+(?:the\s+)?($token|\d+)(?:\s+(?:one|result))?$"""
        ).find(text)
        if (match != null) return tokenNumber(match.groupValues[1])
        val bare = Regex("""^(?:the\s+)?($token)(?:\s+one)?$""").find(text) ?: return null
        return tokenNumber(bare.groupValues[1])
    }

    private fun tokenNumber(token: String): Int? {
        token.toIntOrNull()?.let { return it }
        return numberWords()[token]
    }

    private fun numberWords(): Map<String, Int> = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20,
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5,
        "sixth" to 6, "seventh" to 7, "eighth" to 8, "ninth" to 9, "tenth" to 10
    )
}
