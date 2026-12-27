package uk.pixelinteractor.app.nav

data class ParsedCommand(
    val kind: Kind,
    val argument: String = ""
) {
    enum class Kind {
        GO_TO_SLEEP,
        WAKE_UP,
        APP_SWITCHER,
        WHATS_THE_PLAN,
        SANDBOX,
        BACK_OUT,
        NEXT_ONE,
        SKIP_THIS,
        STAY_HERE,
        READ_AGAIN,
        MARK_IT,
        TAKE_ME_HOME,
        NEXT_PAGE,
        PREVIOUS_PAGE,
        HOME_PAGE,
        JUMP_FORWARD,
        JUMP_BACK,
        MAP_PAGE,
        JUMP_TO_CONTENT,
        TAP,
        READ_ONLY,
        FILL_FORM,
        CONFIRMED,
        STOP_DICTATING,
        PREVIOUS_TEXT_BOX,
        NAMED_TEXT_BOX,
        REPLACE_WORD,
        YOUTUBE_SEARCH,
        YOUTUBE_LINK,
        YOUTUBE_REFUSED,
        REMEMBER,
        TASKER,
        LIST_COMMANDS,
        LAUNCH_GEMINI,
        LAUNCH_CHATGPT,
        YES,
        NO,
        SUBMIT,
        UNKNOWN
    }
}

object CommandParser {
    fun normalise(raw: String): String {
        return raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^a-z0-9@.+\\-:/?=&% ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun parse(raw: String): ParsedCommand {
        val text = normalise(raw)
        if (text.isEmpty()) return ParsedCommand(ParsedCommand.Kind.UNKNOWN)

        when (text) {
            "go to sleep", "sleep", "watson sleep" -> return ParsedCommand(ParsedCommand.Kind.GO_TO_SLEEP)
            "wake up", "watson wake up" -> return ParsedCommand(ParsedCommand.Kind.WAKE_UP)
            "app switcher", "recent apps", "show recent apps", "overview", "open app switcher" ->
                return ParsedCommand(ParsedCommand.Kind.APP_SWITCHER)
            "what's the plan", "whats the plan", "what is the plan" ->
                return ParsedCommand(ParsedCommand.Kind.WHATS_THE_PLAN)
            "sandbox", "sandbox mode" -> return ParsedCommand(ParsedCommand.Kind.SANDBOX)
            "back out" -> return ParsedCommand(ParsedCommand.Kind.BACK_OUT)
            "next one" -> return ParsedCommand(ParsedCommand.Kind.NEXT_ONE)
            "skip this" -> return ParsedCommand(ParsedCommand.Kind.SKIP_THIS)
            "stay here" -> return ParsedCommand(ParsedCommand.Kind.STAY_HERE)
            "read again" -> return ParsedCommand(ParsedCommand.Kind.READ_AGAIN)
            "mark it" -> return ParsedCommand(ParsedCommand.Kind.MARK_IT)
            "take me home" -> return ParsedCommand(ParsedCommand.Kind.TAKE_ME_HOME)
            "next page", "next home page" -> return ParsedCommand(ParsedCommand.Kind.NEXT_PAGE)
            "previous page", "previous home page", "last page" ->
                return ParsedCommand(ParsedCommand.Kind.PREVIOUS_PAGE)
            "jump forward", "down five percent", "down 5 percent", "five percent down" ->
                return ParsedCommand(ParsedCommand.Kind.JUMP_FORWARD)
            "jump back", "up five percent", "up 5 percent", "five percent up" ->
                return ParsedCommand(ParsedCommand.Kind.JUMP_BACK)
            "map the page", "what's on this page", "whats on this page", "page map" ->
                return ParsedCommand(ParsedCommand.Kind.MAP_PAGE)
            "jump to content", "jump to the content", "skip to content" ->
                return ParsedCommand(ParsedCommand.Kind.JUMP_TO_CONTENT)
            "fill the form", "fill this form", "fill in the form", "auto fill" ->
                return ParsedCommand(ParsedCommand.Kind.FILL_FORM)
            "confirmed", "confirm" -> return ParsedCommand(ParsedCommand.Kind.CONFIRMED)
            "stop dictating" -> return ParsedCommand(ParsedCommand.Kind.STOP_DICTATING)
            "please go back to the previous text box", "go back to the previous text box",
            "previous text box" -> return ParsedCommand(ParsedCommand.Kind.PREVIOUS_TEXT_BOX)
            "what can you do", "list commands", "familiarise", "familiarize" ->
                return ParsedCommand(ParsedCommand.Kind.LIST_COMMANDS)
            "is tasker installed", "tasker", "detect tasker" ->
                return ParsedCommand(ParsedCommand.Kind.TASKER)
            "launch gemini", "open gemini" -> return ParsedCommand(ParsedCommand.Kind.LAUNCH_GEMINI)
            "launch chatgpt", "open chatgpt" -> return ParsedCommand(ParsedCommand.Kind.LAUNCH_CHATGPT)
            "yes", "yeah", "okay", "ok" -> return ParsedCommand(ParsedCommand.Kind.YES)
            "no" -> return ParsedCommand(ParsedCommand.Kind.NO)
            "submit", "submit the form" -> return ParsedCommand(ParsedCommand.Kind.SUBMIT)
        }

        if (text.startsWith("home page ")) {
            return ParsedCommand(ParsedCommand.Kind.HOME_PAGE, text.removePrefix("home page ").trim())
        }
        if (text.startsWith("go to home page ")) {
            return ParsedCommand(ParsedCommand.Kind.HOME_PAGE, text.removePrefix("go to home page ").trim())
        }

        val youtube = uk.pixelinteractor.app.youtube.YouTubeLinks
        if (youtube.looksLikeHistoryOrLibrary(text) && (text.contains("youtube") || text.contains("watch"))) {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_REFUSED)
        }
        youtube.extractSearchQuery(text)?.let {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_SEARCH, it)
        }
        if (text.contains("youtube.com") || text.contains("youtu.be") || text.startsWith("play ")) {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_LINK, raw.trim())
        }
        if (text == "search youtube" || text == "play" || text == "open youtube") {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_SEARCH, "")
        }

        if (text.startsWith("tap ") || text.startsWith("open ") || text.startsWith("click ")) {
            val name = text.substringAfter(' ').trim()
            if (name.isNotEmpty()) return ParsedCommand(ParsedCommand.Kind.TAP, name)
        }
        if (text.startsWith("read only ") || text.startsWith("read ")) {
            val topic = text.removePrefix("read only ").removePrefix("read ").trim()
            if (topic.isNotEmpty() && topic != "again") {
                return ParsedCommand(ParsedCommand.Kind.READ_ONLY, topic)
            }
        }
        if (text.startsWith("go back to ") && text.contains("box")) {
            return ParsedCommand(ParsedCommand.Kind.NAMED_TEXT_BOX, text.removePrefix("go back to ").trim())
        }
        if (text.startsWith("replace ")) {
            return ParsedCommand(ParsedCommand.Kind.REPLACE_WORD, text.removePrefix("replace ").trim())
        }
        if (text.startsWith("remember ")) {
            return ParsedCommand(ParsedCommand.Kind.REMEMBER, text.removePrefix("remember ").trim())
        }

        return ParsedCommand(ParsedCommand.Kind.UNKNOWN, text)
    }
}
