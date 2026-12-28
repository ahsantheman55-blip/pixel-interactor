package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.nav.ParsedCommand

object ConversationRoute {
    private val controlKinds = setOf(
        ParsedCommand.Kind.GO_TO_SLEEP,
        ParsedCommand.Kind.WAKE_UP,
        ParsedCommand.Kind.APP_SWITCHER,
        ParsedCommand.Kind.SANDBOX,
        ParsedCommand.Kind.BACK_OUT,
        ParsedCommand.Kind.NEXT_ONE,
        ParsedCommand.Kind.SKIP_THIS,
        ParsedCommand.Kind.STAY_HERE,
        ParsedCommand.Kind.READ_AGAIN,
        ParsedCommand.Kind.MARK_IT,
        ParsedCommand.Kind.TAKE_ME_HOME,
        ParsedCommand.Kind.NEXT_PAGE,
        ParsedCommand.Kind.PREVIOUS_PAGE,
        ParsedCommand.Kind.HOME_PAGE,
        ParsedCommand.Kind.JUMP_FORWARD,
        ParsedCommand.Kind.JUMP_BACK,
        ParsedCommand.Kind.MAP_PAGE,
        ParsedCommand.Kind.JUMP_TO_CONTENT,
        ParsedCommand.Kind.TAP,
        ParsedCommand.Kind.FILL_FORM,
        ParsedCommand.Kind.CONFIRMED,
        ParsedCommand.Kind.STOP_DICTATING,
        ParsedCommand.Kind.PREVIOUS_TEXT_BOX,
        ParsedCommand.Kind.NAMED_TEXT_BOX,
        ParsedCommand.Kind.REPLACE_WORD,
        ParsedCommand.Kind.YOUTUBE_SEARCH,
        ParsedCommand.Kind.YOUTUBE_LINK,
        ParsedCommand.Kind.YOUTUBE_REFUSED,
        ParsedCommand.Kind.LAUNCH_GEMINI,
        ParsedCommand.Kind.LAUNCH_CHATGPT,
        ParsedCommand.Kind.YES,
        ParsedCommand.Kind.NO,
        ParsedCommand.Kind.SUBMIT,
        ParsedCommand.Kind.VOLUME,
        ParsedCommand.Kind.LIST_VOICES,
        ParsedCommand.Kind.NEXT_VOICE,
        ParsedCommand.Kind.CHOOSE_VOICE,
        ParsedCommand.Kind.SPEECH_FASTER,
        ParsedCommand.Kind.SPEECH_SLOWER,
        ParsedCommand.Kind.CONTINUOUS_MODE,
        ParsedCommand.Kind.INTERACTIVE_MODE,
        ParsedCommand.Kind.READ_SCREEN,
        ParsedCommand.Kind.PAUSE_READING,
        ParsedCommand.Kind.LOOP_DONE,
        ParsedCommand.Kind.MULTI_AI_START,
        ParsedCommand.Kind.MULTI_AI_CONFIG,
        ParsedCommand.Kind.MULTI_AI_CAPTURE,
        ParsedCommand.Kind.MULTI_AI_COMPARE,
        ParsedCommand.Kind.MULTI_AI_SHUFFLE,
        ParsedCommand.Kind.MULTI_AI_WHAT,
        ParsedCommand.Kind.SCREEN_READER_REFUSED,
        ParsedCommand.Kind.NANO_STATUS,
        ParsedCommand.Kind.NEW_CONVERSATION,
        ParsedCommand.Kind.OPEN_SITE,
        ParsedCommand.Kind.STOP_SPEAKING,
        ParsedCommand.Kind.LAUNCH_APP,
        ParsedCommand.Kind.WIKI_LOOKUP,
        ParsedCommand.Kind.YOUTUBE_LECTURE,
        ParsedCommand.Kind.RETURN_ARTICLE,
        ParsedCommand.Kind.READ_MORE
    )

    fun shouldConverse(kind: ParsedCommand.Kind, text: String): Boolean {
        if (text.isBlank()) return false
        if (kind in controlKinds) return false
        if (NamedSites.match(text) != null) return false
        if (isExplicitResearch(text)) return false
        return kind == ParsedCommand.Kind.UNKNOWN || kind == ParsedCommand.Kind.RESEARCH
    }

    fun isExplicitResearch(text: String): Boolean {
        val value = text.lowercase().trim()
        return value.startsWith("research ") ||
            value.startsWith("deep research") ||
            value.startsWith("light research") ||
            value.startsWith("shortlist ") ||
            value == "make a plan" ||
            value.startsWith("make a plan ")
    }

    fun trimHistory(history: List<Pair<String, String>>, keep: Int = 8): List<Pair<String, String>> {
        return if (history.size <= keep) history else history.takeLast(keep)
    }

    fun buildPrompt(userText: String, history: List<Pair<String, String>>, contextSummary: String): String {
        val turns = trimHistory(history).joinToString("\n") { (user, reply) ->
            "Ahsan: $user\nWatson: $reply"
        }
        return """
            You are Watson, Ahsan's warm, concise British English voice companion on a Pixel.
            Reply in plain spoken sentences, 1 to 3 sentences unless he asks for detail.
            No markdown, no raw URLs, no bullet symbols.
            Separate any background context from the user's actual question.
            Answer the question. Never echo the user's whole message back.
            If Ahsan clearly wants Wikipedia, a YouTube lecture, to return to the article, or to read more, put one directive first: [ACTION:WIKI:query], [ACTION:YOUTUBE:query], [ACTION:RETURN_ARTICLE], or [ACTION:READ_MORE]. Then speak the reply.
            Context: ${contextSummary.ifBlank { "none" }}
            Recent conversation:
            ${turns.ifBlank { "none" }}
            Ahsan now says: $userText
        """.trimIndent()
    }

    fun spokenReply(reply: String, userText: String): String {
        val cleaned = reply
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("[*_`#>•\\-]{1,}"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isBlank()) return "I heard you. Please ask that again in a short question."
        if (cleaned.equals(userText.trim(), ignoreCase = true) || cleaned.contains(userText.trim()) && userText.length > 80) {
            return "I have the background. Ask the question you want answered."
        }
        return cleaned
    }
}
