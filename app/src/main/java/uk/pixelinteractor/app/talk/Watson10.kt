package uk.pixelinteractor.app.talk

/**
 * Watson 1.0 live speech router.
 * Two modes only: command and dictation. One brief buffer.
 */
object Watson10 {
    enum class Session { NONE, COMMAND, DICTATION }

    data class Brief(
        val intent: String = "",
        val commands: List<String> = emptyList(),
        val dictation: String = "",
        val targetAi: String = "",
        val waiting: Boolean = false,
        val tidy: Boolean = false
    ) {
        fun isEmpty(): Boolean =
            intent.isBlank() && commands.isEmpty() && dictation.isBlank() && targetAi.isBlank()

        fun text(): String {
            val parts = mutableListOf<String>()
            if (intent.isNotBlank()) parts += intent
            parts += commands
            if (dictation.isNotBlank()) parts += dictation
            return parts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        }

        fun query(): String {
            val spoken = dictation.ifBlank { commands.joinToString(" ") }
            return stripIntent(spoken.ifBlank { text() })
        }
    }

    data class State(
        val session: Session = Session.NONE,
        val brief: Brief = Brief(),
        val diagnostics: Boolean = false,
        val stuck: Boolean = false,
        val lastList: String = "",
        val listOpen: Boolean = false,
        val diagnoseStep: Int = 0,
        val pendingChoice: List<String> = emptyList()
    )

    data class Decision(
        val action: String,
        val text: String = "",
        val speak: String = "",
        val ignore: Boolean = false,
        val next: State? = null
    )

    private val fillers = listOf(
        "please", "can you", "could you", "would you", "i want to", "help me", "lets", "let's"
    )

    private val openDictation = listOf(
        "let me dictate", "take this down", "commence dictation", "begin dictation",
        "start dictation", "dictation mode", "dictation"
    )
    private val openCommand = listOf(
        "commence command", "begin commands", "start commands", "begin command",
        "start command", "command mode", "commands"
    )
    private val endDictation = listOf(
        "thats the dictation", "that's the dictation", "done dictating",
        "finish dictation", "end dictation"
    )
    private val endCommand = listOf(
        "done with commands", "finish commands", "end commands", "end command"
    )
    private val deleteDictation = listOf(
        "wipe the dictation", "bin the dictation", "clear dictation", "delete dictation"
    )
    private val deleteCommands = listOf(
        "wipe the commands", "clear commands", "delete commands so far"
    )
    private val deleteAll = listOf(
        "wipe the lot", "clear everything", "delete everything", "start again",
        "start over", "scratch that"
    )
    private val diagnosticsOpen = listOf(
        "what went wrong", "whats wrong", "what's wrong", "diagnostics mode",
        "diagnose this", "diagnostics"
    )
    private val parked = listOf(
        "try nano", "use nano", "switch to nano", "nano please", "read complex web",
        "complex web", "app switcher", "recent apps", "ocr this", "scan this screen",
        "talkback learning", "lets explore more controls", "let's explore more controls",
        "undo", "put it back", "take that back", "reverse that", "resume research",
        "session resume"
    )
    private val oldModes = listOf(
        "enter application mode", "enter research mode", "enter search mode",
        "enter entertainment mode", "enter browsing mode", "phone navigation",
        "end phone navigation", "free browsing", "internet session"
    )
    private val researchVerbs = listOf(
        "research", "investigate", "explore", "search", "ask", "check", "compare",
        "evaluate", "collect", "curate", "look up", "find out", "find me",
        "find information", "find out about"
    )
    private val immediate = listOf(
        "tap", "click", "press", "hit", "select", "choose", "push",
        "go to", "go home", "home screen", "scroll", "swipe", "type", "edit",
        "toggle", "list", "next", "skip", "previous", "go back", "back a page",
        "where am i", "what is this", "read the screen", "find", "play", "pause",
        "resume", "download", "open", "launch", "help", "repeat what i said",
        "back to watson", "collect", "more", "close list", "jump to top",
        "jump to bottom", "volume", "stop", "links", "headings", "buttons",
        "text fields", "images", "paragraphs", "controls", "grid", "go to grid"
    )

    fun normal(raw: String): String =
        raw.lowercase()
            .replace("'", "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun stripFiller(raw: String): String {
        var text = normal(raw)
        var changed = true
        while (changed) {
            changed = false
            for (filler in fillers.sortedByDescending { it.length }) {
                val f = normal(filler)
                if (text == f) return ""
                if (text.startsWith("$f ")) {
                    text = text.removePrefix("$f ").trim()
                    changed = true
                }
            }
        }
        return text
    }

    fun wholeWord(hay: String, word: String): Boolean {
        val h = " ${normal(hay)} "
        val w = normal(word)
        if (w.isBlank()) return false
        return h.contains(" $w ")
    }

    fun isSend(raw: String, briefWaiting: Boolean): Boolean {
        val text = normal(raw)
        if (text.isBlank()) return false
        if (endDictation.any { text == normal(it) || text.startsWith(normal(it) + " ") }) return false
        if (endCommand.any { text == normal(it) || text.startsWith(normal(it) + " ") }) return false
        val watsonSends = listOf(
            "watson send", "watson over", "watson its done", "watson it's done",
            "watson now", "watson okay", "watson ok"
        )
        if (watsonSends.any { text == normal(it) || text.contains(normal(it)) }) {
            return true
        }
        val words = listOf("send", "submit", "dispatch", "proceed", "finish", "complete")
        if (words.any { wholeWord(text, it) }) return true
        if (briefWaiting && (wholeWord(text, "now") || wholeWord(text, "okay") || wholeWord(text, "ok"))) {
            return true
        }
        return false
    }

    fun isWake(raw: String): Boolean {
        val text = normal(raw)
        return text == "wake up" || text.startsWith("wake up ") ||
            text == "hello watson" || text == "hello dr watson" || text == "are you there"
    }

    fun isSleep(raw: String): Boolean {
        val text = normal(raw)
        return text.contains("sleep dr watson") || text == "go to sleep" ||
            text.contains("go to sleep") || text == "hush" || text == "be quiet for now"
    }

    fun isGoodbye(raw: String): Boolean = normal(raw) == "au revoir" || normal(raw).contains("au revoir")

    fun isStop(raw: String): Boolean {
        val text = stripFiller(raw)
        return text in setOf("stop", "halt", "enough", "cancel that", "leave it")
    }

    fun parkedPhrase(raw: String): Boolean {
        val text = stripFiller(raw)
        return parked.any { text == normal(it) || text.startsWith(normal(it) + " ") }
    }

    fun oldModePhrase(raw: String): Boolean {
        val text = stripFiller(raw)
        return oldModes.any { text == normal(it) || text.contains(normal(it)) } ||
            (text.startsWith("enter ") && text.contains("mode")) ||
            (text.startsWith("switch to ") && text.contains("mode"))
    }

    fun researchIntent(raw: String): String? {
        val text = stripFiller(raw)
        val verbs = listOf(
            "investigate" to "research",
            "explore" to "research",
            "research" to "research",
            "compare" to "research",
            "evaluate" to "research",
            "curate" to "curate",
            "collect" to "collect",
            "ask" to "ask",
            "check" to "search",
            "search" to "search",
            "find out about" to "search",
            "find information" to "search",
            "find me" to "search",
            "look up" to "search"
        )
        verbs.sortedByDescending { it.first.length }.forEach { (phrase, intent) ->
            if (text == phrase || text.startsWith("$phrase ")) return intent
        }
        return null
    }

    fun isImmediate(raw: String): Boolean {
        val text = stripFiller(raw)
        if (text.isBlank()) return false
        if (text.startsWith("tap") || text.startsWith("click") || text.startsWith("press ")) return true
        if (uk.pixelinteractor.app.scout.PlaylistName.number(text) != null) return true
        return immediate.any { text == it || text.startsWith("$it ") }
    }

    fun isTap(raw: String): Boolean {
        val text = stripFiller(raw)
        return text == "tap" || text.startsWith("tap ") || text == "click" || text.startsWith("click ") ||
            text.startsWith("press ")
    }

    fun namedAi(raw: String): String {
        val text = normal(raw)
        return when {
            text.contains("gemini") -> "Gemini"
            text.contains("claude") -> "Claude"
            text.contains("chatgpt") || text.contains("chat gpt") -> "ChatGPT"
            text.contains("perplexity") -> "Perplexity"
            text.contains("grok") || text.contains("grog") || text.contains("grock") -> "Grok"
            else -> ""
        }
    }

    fun stripIntent(raw: String): String {
        var text = raw.trim()
        val prefixes = researchVerbs.sortedByDescending { it.length }
        val lower = text.lowercase()
        for (prefix in prefixes) {
            if (lower == prefix) return ""
            if (lower.startsWith("$prefix ")) {
                text = text.substring(prefix.length).trim()
                break
            }
        }
        return text.replace(Regex("(?i)^(for|about|into)\\s+"), "").trim()
    }

    fun decide(raw: String, state: State): Decision {
        val original = raw.trim()
        val text = normal(original)
        val stripped = stripFiller(original)
        if (text.isBlank()) return Decision("ignore", ignore = true)

        if (state.stuck) {
            if (text in setOf("ready", "go on", "send", "window ready", "its ready", "it's ready") ||
                isSend(original, true)
            ) {
                return Decision("stuck-ready", original, next = state.copy(stuck = false))
            }
            val opensMode = (openDictation + openCommand).any { stripped == normal(it) || text == normal(it) }
            if (isStop(original) || isSleep(original) || isWake(original) || isGoodbye(original) || opensMode) {
                // Leave the fallback and handle the phrase normally.
                val cleared = state.copy(stuck = false)
                val inner = decide(original, cleared)
                return inner.copy(next = inner.next ?: cleared)
            } else if (stripped == "next ai" || stripped == "another ai") {
                return Decision("next-ai", original, next = state.copy(stuck = false))
            } else {
                return Decision("stuck-wait", original, speak = "I am stuck. Set up the window with your screen reader, then say ready.")
            }
        }

        if (state.diagnoseStep > 0) {
            return decideDiagnose(original, state)
        }

        if (state.pendingChoice.isNotEmpty()) {
            val pick = state.pendingChoice.firstOrNull { stripped.contains(normal(it)) || text.contains(normal(it)) }
            if (pick != null) {
                return Decision("choice", pick, next = state.copy(pendingChoice = emptyList()))
            }
        }

        if (isWake(original)) return Decision("wake", original)
        if (isSleep(original)) return Decision("sleep", original)
        if (isGoodbye(original)) return Decision("goodbye", original)
        if (isStop(original)) return Decision("stop", original)

        if (diagnosticsOpen.any { stripped == normal(it) || text == normal(it) }) {
            return Decision("diagnostics", original, next = state.copy(diagnostics = true))
        }
        if (stripped.startsWith("diagnose this with") || text.startsWith("diagnose this with")) {
            return Decision(
                "diagnose-start",
                original,
                speak = "Tell me your view first.",
                next = state.copy(diagnoseStep = 1, diagnostics = true)
            )
        }

        openDictation.sortedByDescending { it.length }.firstOrNull { stripped == normal(it) || text == normal(it) }?.let {
            return Decision(
                "open-dictation",
                original,
                speak = "Dictation mode.",
                next = state.copy(session = Session.DICTATION, brief = state.brief.copy(waiting = false))
            )
        }
        openCommand.sortedByDescending { it.length }.firstOrNull { stripped == normal(it) || text == normal(it) }?.let {
            return Decision(
                "open-command",
                original,
                speak = "Command mode.",
                next = state.copy(session = Session.COMMAND, brief = state.brief.copy(waiting = false))
            )
        }

        val waiting = state.brief.waiting && !state.brief.isEmpty()
        if (state.session == Session.NONE && stripped in setOf("send that again", "ask that again", "resend")) {
            return Decision("send-again", original)
        }
        if (state.session == Session.NONE && isSend(original, waiting)) {
            return if (waiting) Decision("send", original)
            else Decision("ignore", ignore = true)
        }

        if (state.session == Session.NONE) {
            if (deleteAll.any { stripped == normal(it) } && !state.brief.isEmpty()) {
                return Decision("delete-all", original, speak = "Brief cleared.", next = state.copy(brief = Brief()))
            }
            // v41: commands are not ignored outside a session. Chained commands after "end command"
            // run without re-announcing the mode. Free speech that is not a command is still ignored.
            if (stripped.startsWith("send the design") || stripped.startsWith("send the log")) {
                return Decision("send-doc", original)
            }
            if (stripped == "next ai" || stripped == "another ai" || stripped == "try another one" ||
                stripped == "the next one please"
            ) {
                return Decision("next-ai", original)
            }
            if (stripped == "send that again" || stripped == "ask that again" || stripped == "resend") {
                return Decision("send-again", original)
            }
            if (parkedPhrase(original)) {
                return Decision("parked", original, speak = "That is parked.")
            }
            if (outsideCommand(original)) {
                return Decision("command", original)
            }
            return Decision("ignore", original, ignore = true)
        }

        if (state.session == Session.DICTATION) {
            endDictation.sortedByDescending { it.length }.firstOrNull {
                stripped == normal(it) || text == normal(it) || stripped.endsWith(" ${normal(it)}")
            }?.let {
                val leftover = stripped.removeSuffix(normal(it)).trim()
                val brief = if (leftover.isBlank()) state.brief else state.brief.copy(
                    dictation = join(state.brief.dictation, leftover)
                )
                return Decision(
                    "end-dictation",
                    leftover,
                    speak = "Dictation ended.",
                    next = state.copy(session = Session.NONE, brief = brief.copy(waiting = !brief.isEmpty()))
                )
            }
            if (deleteDictation.any { stripped == normal(it) }) {
                return Decision(
                    "delete-dictation",
                    original,
                    speak = "Dictation cleared.",
                    next = state.copy(brief = state.brief.copy(dictation = ""))
                )
            }
            return Decision("dictate", original, next = state)
        }

        // Command session
        endCommand.sortedByDescending { it.length }.firstOrNull {
            stripped == normal(it) || text == normal(it)
        }?.let {
            return Decision(
                "end-command",
                original,
                speak = "Command ended.",
                next = state.copy(session = Session.NONE, brief = state.brief.copy(waiting = !state.brief.isEmpty()))
            )
        }
        if (deleteDictation.any { stripped == normal(it) }) {
            return Decision("delete-dictation", original, speak = "Dictation cleared.", next = state.copy(brief = state.brief.copy(dictation = "")))
        }
        if (deleteCommands.any { stripped == normal(it) }) {
            return Decision("delete-commands", original, speak = "Commands cleared.", next = state.copy(brief = state.brief.copy(commands = emptyList(), intent = "")))
        }
        if (deleteAll.any { stripped == normal(it) }) {
            return Decision("delete-all", original, speak = "Brief cleared.", next = state.copy(brief = Brief()))
        }
        if (parkedPhrase(original)) {
            return Decision("parked", original, speak = "That is parked.")
        }
        if (oldModePhrase(original)) {
            return Decision("old-mode", original, speak = "Say command mode or dictation mode.")
        }
        if (stripped.startsWith("send the design") || stripped.startsWith("send the log") ||
            text.startsWith("send the design") || text.startsWith("send the log")
        ) {
            return Decision("send-doc", original)
        }
        if (stripped == "next ai" || stripped == "another ai" || stripped == "try another one" ||
            stripped == "the next one please"
        ) {
            return Decision("next-ai", original)
        }
        if (stripped == "send that again" || stripped == "ask that again" || stripped == "resend") {
            return Decision("send-again", original)
        }
        if (collectTopic(original) != null) {
            val brief = state.brief.copy(intent = "collect", commands = state.brief.commands + original)
            return Decision("brief-add", original, speak = "Added to the brief.", next = state.copy(brief = brief))
        }
        if (isTap(original) || isImmediate(original)) {
            return Decision("command", original)
        }
        val intent = researchIntent(original)
        if (intent != null) {
            val ai = namedAi(original)
            val brief = state.brief.copy(
                intent = intent,
                commands = state.brief.commands + original,
                targetAi = ai.ifBlank { state.brief.targetAi },
                tidy = intent == "curate" || state.brief.tidy
            )
            return Decision("brief-add", original, speak = "Added to the brief.", next = state.copy(brief = brief))
        }
        if (isSend(original, state.brief.waiting || !state.brief.isEmpty())) {
            // finish/complete inside a command session close? Spec: finish dictation/commands close.
            // Bare finish while a session is open is not listed as send until after end.
            if (stripped in setOf("finish", "complete", "send", "submit", "dispatch", "proceed") ||
                isSend(original, true)
            ) {
                return Decision("command", original)
            }
        }
        // Unrecognised command while a brief is open: accept it into the brief, never crash.
        val brief = state.brief.copy(commands = state.brief.commands + original)
        return Decision("brief-add", original, speak = "Added to the brief.", next = state.copy(brief = brief))
    }

    private fun decideDiagnose(original: String, state: State): Decision {
        val text = normal(original)
        if (isStop(original)) return Decision("stop", original, next = state.copy(diagnoseStep = 0))
        return when (state.diagnoseStep) {
            1 -> Decision(
                "diagnose-view",
                original,
                speak = "I will wait in Grok. Give your refined query.",
                next = state.copy(diagnoseStep = 2)
            )
            2 -> Decision(
                "diagnose-send",
                original,
                next = state.copy(diagnoseStep = 0)
            )
            else -> Decision("diagnostics", original)
        }.let { decision ->
            if (text.isBlank()) Decision("ignore", ignore = true) else decision
        }
    }

    private val looseLeads = listOf(
        "fire up", "bring up", "boot up", "pull up", "hop into", "hop over to", "jump into",
        "start up", "load up", "google", "look up", "look for", "search the web for",
        "ask grok", "grok", "sage", "is sage", "check sage", "working box", "read the working box",
        "list the working box", "handover", "hand over", "share this to", "share to", "pass this to"
    )

    /** A phrase outside a session that Watson should act on rather than ignore. */
    fun outsideCommand(raw: String): Boolean {
        val text = stripFiller(raw)
        if (text.isBlank()) return false
        if (isImmediate(raw) || isTap(raw)) return true
        if (researchIntent(raw) != null) return true
        if (looseLeads.any { text == it || text.startsWith("$it ") }) return true
        if (text.startsWith("return to watson") || text.startsWith("watson come back")) return true
        if (parkedPhrase(raw) || oldModePhrase(raw)) return true
        return false
    }

    /** "collect" with a topic inside a brief sets the brief intent to gathering links. */
    fun collectTopic(raw: String): String? {
        val text = stripFiller(raw)
        val leads = listOf("collect links about ", "collect links on ", "collect information about ", "collect information on ", "collect ")
        for (lead in leads) {
            if (text.startsWith(lead)) {
                val rest = text.removePrefix(lead).trim()
                if (rest.isBlank()) return null
                if (rest in setOf("links", "all the links", "the links", "all links", "this page", "this information", "the references", "references")) return null
                if (rest.startsWith("all the links") || rest.startsWith("the references")) return null
                return rest
            }
        }
        return null
    }

    fun apply(state: State, decision: Decision): State = decision.next ?: state

    private fun join(left: String, right: String): String =
        listOf(left, right).filter { it.isNotBlank() }.joinToString(" ").trim()
}
