package uk.pixelinteractor.app.talk

import uk.pixelinteractor.app.research.CommandMatch
import uk.pixelinteractor.app.scout.LoopPunct
import uk.pixelinteractor.app.scout.PlaylistName

object ModeRouter {
    enum class Mode { FREE, APPLICATION, RESEARCH, SEARCH, ENTERTAINMENT, BROWSING }

    data class State(
        val mode: Mode = Mode.FREE,
        val pendingYesNo: Boolean = false,
        val listing: Boolean = false,
        val lastList: String = "",
        val curation: Boolean = false
    )

    data class Route(
        val step: String,
        val action: String,
        val target: String = "",
        val speak: String = "",
        val fallthrough: Boolean = false
    )

    fun route(raw: String, state: State): Route {
        val prepared = TalkEntry.prepare(raw)
        val text = prepared.cleaned.ifBlank { prepared.rewritten }
        val lower = LoopPunct.normal(text)
        global(lower, text, state)?.let { return it }
        if (state.pendingYesNo && (CommandMatch.yes(text) || CommandMatch.no(text) || lower in yesNo)) {
            return Route("pending", "answer", text)
        }
        opener(lower)?.let { return it }
        modeCommand(lower, text, state)?.let { return it }
        shared(lower, text, state)?.let { return it }
        if (state.mode == Mode.FREE) return Route("free", "fallthrough", text, fallthrough = true)
        if (state.mode == Mode.SEARCH || state.mode == Mode.RESEARCH) {
            if (isSearchOpener(lower) || lower == "more results" || lower == "use mojeek" || PlaylistName.number(lower) != null) {
                return Route("mode", "search", text)
            }
        }
        if (state.mode == Mode.RESEARCH && researchish(lower)) return Route("mode", "research", text)
        return Route("unknown", "heard", text, AskRoute.heardBack(raw))
    }

    fun modeName(mode: Mode): String = when (mode) {
        Mode.FREE -> "free browsing"
        Mode.APPLICATION -> "application mode"
        Mode.RESEARCH -> "research mode"
        Mode.SEARCH -> "search mode"
        Mode.ENTERTAINMENT -> "entertainment mode"
        Mode.BROWSING -> "browsing mode"
    }

    fun parseMode(raw: String): Mode? {
        val lower = LoopPunct.normal(raw)
        return when {
            lower.contains("application") || lower == "phone" -> Mode.APPLICATION
            lower.contains("research") -> Mode.RESEARCH
            lower.contains("search") && !lower.startsWith("search ") -> Mode.SEARCH
            lower.contains("entertainment") -> Mode.ENTERTAINMENT
            lower.contains("browsing") || lower.contains("browse") -> Mode.BROWSING
            else -> null
        }
    }

    private val yesNo = setOf("yes please", "thats right", "that's right", "go on", "no thanks")

    private fun global(lower: String, text: String, state: State): Route? {
        if (lower == "stop") return Route("global", "stop")
        if (lower == "help" || lower == "what can i say") return Route("global", "help", speak = helpFor(state.mode))
        if (lower.contains("go to sleep") || lower == "sleep now") return Route("global", "sleep")
        if (lower.startsWith("wake up") || lower.startsWith("hello dr watson") || lower == "hello watson") return Route("global", "wake")
        if (lower == "exit" || lower.startsWith("exit ") && lower.contains("mode")) return Route("global", "exit", lower)
        if (lower.startsWith("enter ") || lower.startsWith("start ") && lower.contains("mode")) return Route("global", "enter", lower)
        if (lower == "phone navigation") return Route("global", "enter", "application")
        if (lower == "end phone navigation") return Route("global", "exit", "application")
        if (lower == "back to watson") return Route("global", "back to watson")
        if (lower == "back to research") return Route("global", "back to research")
        if (lower == "scratch that" || lower == "cancel question now" || lower == "cancel request") return Route("global", "scratch")
        if (lower == "repeat what i said") return Route("global", "repeat")
        if (lower in setOf("curation mode", "curate this list", "sort this lot out", "curate")) return Route("opener", "research curation")
        if (lower.startsWith("let's do some work on the internet") || lower.startsWith("lets do some work on the internet") ||
            lower.startsWith("try the internet") || lower.startsWith("work on the internet")
        ) return Route("opener", "research internet", text)
        return null
    }

    private fun opener(lower: String): Route? {
        if (lower.startsWith("enter ") || (lower.startsWith("start ") && lower.contains("mode"))) {
            return Route("opener", "enter", lower)
        }
        return null
    }

    private fun modeCommand(lower: String, text: String, state: State): Route? {
        val number = PlaylistName.number(lower)
        if (state.pendingYesNo && number != null) return Route("pending", "ignore number")
        return when (state.mode) {
            Mode.APPLICATION -> application(lower, text, state, number)
            Mode.BROWSING -> browsing(lower, text, number)
            Mode.ENTERTAINMENT -> entertainment(lower, text, number)
            Mode.RESEARCH -> research(lower, text, state, number)
            Mode.SEARCH -> search(lower, text, number)
            Mode.FREE -> null
        }
    }

    private fun application(lower: String, text: String, state: State, number: Int?): Route? {
        if (lower.startsWith("move to level") || lower.startsWith("change to level")) return null
        if (lower.startsWith("move to ") || lower.startsWith("switch to ")) {
            val target = lower.substringAfter(" ").substringAfter(" ").trim()
            return Route("mode", "ask go to", target, "Do you mean go to $target?")
        }
        if (lower.startsWith("can you find ")) return Route("mode", "phone", text)
        if (lower == "play" || lower.startsWith("play ")) return Route("mode", "phone", "play")
        if (lower.startsWith("download ")) return Route("mode", "download", text)
        if (number != null && (state.lastList == "controls" || state.lastList == "switcher" || state.listing || state.lastList.isBlank())) {
            return Route("mode", "phone", text)
        }
        val phone = listOf(
            "list controls", "controls", "talk controls", "let's talk about the controls", "lets talk about the controls",
            "all controls", "more", "next", "previous", "first", "next control", "previous control", "what is this",
            "tap", "scroll up", "scroll down", "swipe left", "swipe right", "swipe up", "swipe down", "page up", "page down",
            "jump to top", "jump to bottom", "go back", "go home", "previous app", "recent apps", "app switcher",
            "close this app", "close all apps", "main content", "start at the main content", "read the screen", "ocr this",
            "scan this screen", "list headings", "next heading", "previous heading", "done exploring",
            "i'm going to help you with talkback", "im going to help you with talkback", "let's explore more controls",
            "lets explore more controls", "let's explore this unknown application", "lets explore this unknown application"
        )
        if (lower in phone || lower.startsWith("what is ") || lower.startsWith("tap ") || lower.startsWith("type ") ||
            lower.startsWith("edit ") || lower.startsWith("select ") || lower.startsWith("toggle ") || lower.startsWith("adjust ") ||
            lower.startsWith("go to ") || lower.startsWith("launch ") || lower.startsWith("open ") || lower.startsWith("close ") ||
            lower.startsWith("find ") || lower.startsWith("explore ") || lower.startsWith("i think this is ")
        ) return Route("mode", "phone", text)
        return null
    }

    private fun browsing(lower: String, text: String, number: Int?): Route? {
        if (lower.startsWith("move to level") || lower.startsWith("change to level") || lower.startsWith("first level")) {
            return Route("mode", "browse", text)
        }
        if (lower.startsWith("move to ") || lower.startsWith("switch to ")) {
            val target = lower.substringAfter("to ").trim()
            return Route("mode", "ask go to", target, "Do you mean go to $target?")
        }
        if (lower.startsWith("can you find ") || lower.startsWith("find ")) return Route("mode", "browse", text)
        if (number != null) return Route("mode", "browse", text)
        val keys = listOf(
            "links", "headings", "list headings", "collect headings", "collect all the links on this page", "next", "previous",
            "skip", "open this link", "follow this link", "skip to next page", "page up", "page down", "skip to next paragraph",
            "skip to previous paragraph", "skip to main article", "skip to main body", "skip to content", "next list item",
            "previous list item", "skip list", "go back in lists", "next cell", "previous cell", "next row", "previous row",
            "next column", "previous column", "describe the table", "next bold text", "next italic text", "marked text",
            "brief summary", "main body", "read", "keep reading", "carry on"
        )
        if (lower in keys || lower.startsWith("skip ") || lower.startsWith("go back") || lower.startsWith("skip past ") ||
            lower.startsWith("find ")
        ) return Route("mode", "browse", text)
        return null
    }

    private fun entertainment(lower: String, text: String, number: Int?): Route? {
        if (number != null) return Route("mode", "entertain", text)
        if (lower.startsWith("play") || lower.startsWith("find ") || lower.startsWith("download ") ||
            lower.contains("playlist") || lower in setOf("pause", "resume", "next track", "volume up", "louder", "volume down", "quieter", "next") ||
            lower.startsWith("volume ") || lower == "open this in the youtube app" || lower == "add this to the media box" ||
            lower == "play it" || lower == "play this playlist" || lower.startsWith("play ")
        ) return Route("mode", "entertain", text)
        return null
    }

    private fun research(lower: String, text: String, state: State, number: Int?): Route? {
        if (lower in setOf("tap", "type") || lower.startsWith("tap ") || lower.startsWith("type ") || lower.startsWith("adjust ") || lower.startsWith("toggle ")) {
            return Route("mode", "refuse app", speak = "That controls the app. Say enter application mode.")
        }
        if (lower.startsWith("move to ") || lower.startsWith("switch to ")) {
            val target = lower.substringAfter("to ").trim()
            return Route("mode", "ask go to", target, "Do you mean go to $target?")
        }
        if (number != null) return Route("mode", "research number", text)
        if (lower.startsWith("follow link ")) return Route("mode", "research", text)
        if (lower.startsWith("open ") || lower.startsWith("keep ") || researchish(lower) || isSearchOpener(lower)) return Route("mode", "research", text)
        return null
    }

    private fun search(lower: String, text: String, number: Int?): Route? {
        if (lower.startsWith("can you find ") || lower.startsWith("find ") || isSearchOpener(lower) || number != null ||
            lower.startsWith("open ") || lower.startsWith("keep ") || lower == "more results" || lower == "next" || lower == "use mojeek"
        ) return Route("mode", "search", text)
        return null
    }

    private fun shared(lower: String, text: String, state: State): Route? {
        if (AskRoute.isAsk(text) || AskRoute.looksLikeAsk(text)) return Route("shared", "ask", text)
        if (lower in setOf("bring this back", "next ai") || lower.startsWith("take this to ") || lower.startsWith("check this with ")) {
            return Route("shared", "ask", text)
        }
        if (lower.startsWith("go to heading ")) return Route("shared", "fallthrough", text, fallthrough = true)
        if (lower.startsWith("go to ") || lower.startsWith("launch ")) return Route("shared", "go to", text)
        if (lower.contains("bullet point")) return Route("shared", "bullet", text)
        if (lower.startsWith("list the ") && lower.contains("box") || lower.startsWith("list contacts") || lower.startsWith("list tradespeople")) {
            return Route("shared", "research", text)
        }
        if (lower == "where am i") return Route("shared", "where", text)
        if (lower.startsWith("move to ") || lower.startsWith("switch to ")) {
            if (lower.startsWith("move to level") || lower.startsWith("change to level")) return null
            val target = lower.substringAfter("to ").trim()
            return Route("shared", "ask go to", target, "Do you mean go to $target?")
        }
        return null
    }

    private fun isSearchOpener(lower: String): Boolean =
        lower.startsWith("search ") || lower == "search" || lower.startsWith("news ") || lower.startsWith("entertainment ") ||
            lower.startsWith("curator ") || lower.startsWith("short ") || lower.startsWith("lengthy ")

    private fun researchish(lower: String): Boolean {
        val starts = listOf(
            "wrap ", "moving on", "next topic", "change of subject", "can we carry", "pick up", "back to ", "reopen ",
            "where was i", "remind me", "take me back", "what was i", "what topics", "list my folders", "compare ",
            "how do these", "where do they", "summarise ", "summarize ", "cross-reference", "trace the", "join ",
            "add ", "remove ", "take ", "undo", "rename ", "call this", "collect all", "grab all", "follow ",
            "next lead", "what's left", "whats left", "another go", "show my boxes", "add this to", "put this in",
            "file this", "list the ", "curate the ", "find something", "move ", "phone number", "telephone",
            "example wordings", "carry ", "fetch ", "create a folder", "make a ", "download", "read this app",
            "read the screen into", "just do automatic", "keep going", "go further", "back a step", "return to the start",
            "follow link", "next five", "what have i got", "leave curation", "keep ", "drop ", "why ", "put "
        )
        return starts.any { lower.startsWith(it) } || lower in setOf("wrap this up", "park this", "phone number", "telephone")
    }

    fun helpFor(mode: Mode): String = when (mode) {
        Mode.FREE -> "You are in free browsing. Say enter application mode, enter research mode, enter search mode, enter entertainment mode, or enter browsing mode."
        Mode.APPLICATION -> "Application mode. Say list controls, tap a number, type, go to an app, or exit."
        Mode.RESEARCH -> "Research mode. Say search, ask Grok, list my folders, follow link, or exit."
        Mode.SEARCH -> "Search mode. Say search, a result number, more results, or exit."
        Mode.ENTERTAINMENT -> "Entertainment mode. Say play, a playlist, or play from the media box, or exit."
        Mode.BROWSING -> "Browsing mode. Say links, headings, next, skip, or exit."
    }
}
