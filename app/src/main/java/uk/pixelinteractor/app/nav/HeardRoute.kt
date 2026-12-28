package uk.pixelinteractor.app.nav

import uk.pixelinteractor.app.research.CurationEngine
import uk.pixelinteractor.app.research.RequestCleaner
import uk.pixelinteractor.app.research.ResultPick
import uk.pixelinteractor.app.research.WebSearch

/**
 * Shared listen routing. Navigator and PhaseTwo call this, and unit tests use the same entry.
 */
object HeardRoute {
    enum class Action {
        CONTROL,
        WIKI_HOME,
        WIKI_SEARCH,
        YOUTUBE_SEARCH,
        YOUTUBE_ASK,
        WEB_SEARCH,
        EXPLORE,
        ASK_TOPIC,
        RESULT_PICK,
        CURATION_FOLLOW_UP,
        UNHANDLED
    }

    data class State(
        val listActive: Boolean = false,
        val listSize: Int = 0,
        val awaitingTopic: Boolean = false,
        val awaitingYoutube: Boolean = false
    )

    data class Decision(
        val action: Action,
        val heard: String,
        val cleaned: String,
        val topic: String = "",
        val command: ParsedCommand,
        val filters: CurationEngine.Filters = CurationEngine.Filters(""),
        val fallbackWeb: Boolean = false
    )

    private val returnYoutube = setOf("back to youtube", "back to the video", "resume video")
    private val bookPhrases = setOf(
        "save this section", "save this part", "save that", "save the whole article",
        "read my book", "what's in my book", "whats in my book"
    )
    private val sourcePhrases = setOf("references", "external links", "show sources")
    private val comeBack = setOf("come back", "come back to it")

    fun decide(raw: String, state: State = State()): Decision {
        val heard = raw.trim()
        val cleaned = RequestCleaner.prepareHeard(heard)
        val spoken = CommandParser.normalise(cleaned.ifBlank { heard })
        val command = CommandParser.parse(cleaned.ifBlank { heard })
        val filters = CurationEngine.parse(cleaned.ifBlank { heard })

        if (heard.isBlank()) {
            return Decision(Action.UNHANDLED, heard, cleaned, command = command, filters = filters)
        }

        if (state.awaitingYoutube && !isHardControl(spoken, command)) {
            val topic = topicKeepingFilters(cleaned, filters, wiki = false)
            return if (topic.isBlank()) {
                Decision(Action.YOUTUBE_ASK, heard, cleaned, command = command, filters = filters)
            } else {
                Decision(Action.YOUTUBE_SEARCH, heard, cleaned, topic, command, filters)
            }
        }

        if (state.awaitingTopic && !isHardControl(spoken, command)) {
            return topicDecision(heard, cleaned, command, filters, spoken, fallbackWeb = true)
        }

        if (state.listActive && state.listSize > 0 && ResultPick.index(cleaned, state.listSize) != null) {
            return Decision(Action.RESULT_PICK, heard, cleaned, command = command, filters = filters)
        }
        if (!state.listActive && ResultPick.isWholePick(cleaned)) {
            return Decision(Action.UNHANDLED, heard, cleaned, command = command, filters = filters)
        }

        if (state.listActive && CurationEngine.followUp(cleaned) != null) {
            return Decision(Action.CURATION_FOLLOW_UP, heard, cleaned, command = command, filters = filters)
        }

        if (isHardControl(spoken, command)) {
            return Decision(Action.CONTROL, heard, cleaned, command = command, filters = filters)
        }

        if (RequestCleaner.mentionsWikipedia(spoken) && spoken !in setOf("back to wikipedia")) {
            val topic = topicKeepingFilters(cleaned, filters, wiki = true)
            return if (topic.isBlank() || RequestCleaner.isWikiHome(cleaned)) {
                Decision(Action.WIKI_HOME, heard, cleaned, command = command, filters = filters)
            } else {
                Decision(Action.WIKI_SEARCH, heard, cleaned, topic, command, filters)
            }
        }

        if (RequestCleaner.mentionsYoutube(spoken) && spoken !in returnYoutube) {
            val topic = topicKeepingFilters(cleaned, filters, wiki = false)
            return if (topic.isBlank() || RequestCleaner.isYoutubeHome(cleaned)) {
                Decision(Action.YOUTUBE_ASK, heard, cleaned, command = command, filters = filters)
            } else {
                Decision(Action.YOUTUBE_SEARCH, heard, cleaned, topic, command, filters)
            }
        }

        WebSearch.queryFrom(cleaned)?.let { query ->
            val topic = RequestCleaner.topicFrom(query).ifBlank { query }
            return if (topic.isBlank()) {
                Decision(Action.ASK_TOPIC, heard, cleaned, command = command, filters = filters)
            } else {
                Decision(Action.WEB_SEARCH, heard, cleaned, topic, command, filters)
            }
        }

        if (command.kind == ParsedCommand.Kind.WIKI_LOOKUP) {
            val topic = command.argument.ifBlank { RequestCleaner.wikiTopic(cleaned) }
            return if (topic.isBlank()) {
                Decision(Action.WIKI_HOME, heard, cleaned, command = command, filters = filters)
            } else {
                Decision(Action.WIKI_SEARCH, heard, cleaned, topic, command, filters)
            }
        }

        if (command.kind == ParsedCommand.Kind.YOUTUBE_SEARCH || command.kind == ParsedCommand.Kind.YOUTUBE_LECTURE) {
            val topic = RequestCleaner.youtubeTopic(command.argument.ifBlank { cleaned })
            return if (topic.isBlank()) {
                Decision(Action.YOUTUBE_ASK, heard, cleaned, command = command, filters = filters)
            } else {
                Decision(Action.YOUTUBE_SEARCH, heard, cleaned, topic, command, filters)
            }
        }

        if (isNaturalExplore(spoken, command)) {
            return topicDecision(heard, cleaned, command, filters, spoken, fallbackWeb = true)
        }

        if (command.kind != ParsedCommand.Kind.UNKNOWN) {
            return Decision(Action.CONTROL, heard, cleaned, command = command, filters = filters)
        }

        val leftover = RequestCleaner.topicFrom(cleaned)
        if (leftover.isNotBlank()) {
            return Decision(Action.EXPLORE, heard, cleaned, leftover, command, filters, fallbackWeb = true)
        }
        if (RequestCleaner.isBareSearchPrompt(cleaned) || spoken.isBlank()) {
            return Decision(Action.ASK_TOPIC, heard, cleaned, command = command, filters = filters)
        }
        return Decision(Action.UNHANDLED, heard, cleaned, command = command, filters = filters)
    }

    fun unhandledSpoken(heard: String, listActive: Boolean = false): String {
        val words = heard.trim().ifBlank { "nothing" }
        val numberHint = if (listActive) " If a list is open, you can also say a number." else ""
        return "I heard: $words. I could not find a search or command for that. Hold to talk and try again.$numberHint"
    }

    fun askTopicSpoken(): String = "What topic should I search for?"

    private fun topicDecision(
        heard: String,
        cleaned: String,
        command: ParsedCommand,
        filters: CurationEngine.Filters,
        spoken: String,
        fallbackWeb: Boolean
    ): Decision {
        if (RequestCleaner.mentionsWikipedia(spoken)) {
            val topic = topicKeepingFilters(cleaned, filters, wiki = true)
            return if (topic.isBlank()) {
                Decision(Action.WIKI_HOME, heard, cleaned, command = command, filters = filters)
            } else {
                Decision(Action.WIKI_SEARCH, heard, cleaned, topic, command, filters)
            }
        }
        if (RequestCleaner.mentionsYoutube(spoken)) {
            val topic = topicKeepingFilters(cleaned, filters, wiki = false)
            return if (topic.isBlank()) {
                Decision(Action.YOUTUBE_ASK, heard, cleaned, command = command, filters = filters)
            } else {
                Decision(Action.YOUTUBE_SEARCH, heard, cleaned, topic, command, filters)
            }
        }
        val topic = topicKeepingFilters(cleaned, filters, wiki = true)
        return if (topic.isBlank() || RequestCleaner.isBareSearchPrompt(cleaned)) {
            Decision(Action.ASK_TOPIC, heard, cleaned, command = command, filters = filters)
        } else {
            Decision(Action.EXPLORE, heard, cleaned, topic, command, filters, fallbackWeb)
        }
    }

    private fun topicKeepingFilters(cleaned: String, filters: CurationEngine.Filters, wiki: Boolean): String {
        val source = filters.query.ifBlank { cleaned }
        return if (wiki) RequestCleaner.wikiTopic(source) else RequestCleaner.youtubeTopic(source)
    }

    private fun isNaturalExplore(spoken: String, command: ParsedCommand): Boolean {
        if (command.kind == ParsedCommand.Kind.UNKNOWN) return spoken.isNotBlank()
        if (isOrdinaryResearch(spoken, command)) return true
        if (command.kind == ParsedCommand.Kind.READ_ONLY && spoken.startsWith("read about ")) return true
        if (spoken.startsWith("search for ") || spoken.startsWith("tell me about ") ||
            spoken.startsWith("what is ") || spoken.startsWith("find me ") ||
            spoken.startsWith("i want to explore ") || spoken.startsWith("look up ")
        ) {
            return command.kind == ParsedCommand.Kind.UNKNOWN ||
                command.kind == ParsedCommand.Kind.READ_ONLY ||
                command.kind == ParsedCommand.Kind.TAP
        }
        return false
    }

    private fun isHardControl(spoken: String, command: ParsedCommand): Boolean {
        if (spoken in comeBack || spoken in returnYoutube || spoken in bookPhrases || spoken in sourcePhrases) {
            return true
        }
        if (spoken == "trust this site" || spoken == "avoid this site" ||
            spoken.startsWith("trust this ") || spoken.startsWith("avoid this ")
        ) {
            return true
        }
        if (spoken.startsWith("trust ") && looksLikeDomain(spoken.removePrefix("trust ").trim())) return true
        if (spoken.startsWith("avoid ") && looksLikeDomain(spoken.removePrefix("avoid ").trim())) return true
        if (spoken == "list my playlists" || spoken.startsWith("create a new playlist called ") ||
            spoken.startsWith("add this to ") || spoken.startsWith("put this in ") ||
            spoken.matches(Regex("""(?:play|open) my .+ playlist"""))
        ) {
            return true
        }
        if (spoken == "stop" || spoken == "stop reading" || spoken == "stop speaking") return true
        return when (command.kind) {
            ParsedCommand.Kind.UNKNOWN,
            ParsedCommand.Kind.WIKI_LOOKUP,
            ParsedCommand.Kind.YOUTUBE_SEARCH,
            ParsedCommand.Kind.YOUTUBE_LECTURE -> false
            ParsedCommand.Kind.RESEARCH, ParsedCommand.Kind.STUDY -> !isOrdinaryResearch(spoken, command)
            ParsedCommand.Kind.READ_ONLY -> !spoken.startsWith("read about ")
            ParsedCommand.Kind.TAP -> spoken.startsWith("tap ") || spoken.startsWith("click ") ||
                spoken.startsWith("open ")
            else -> true
        }
    }

    private fun looksLikeDomain(value: String): Boolean {
        return value.contains('.') || value in setOf("this site", "this website", "this page")
    }

    private fun isOrdinaryResearch(spoken: String, command: ParsedCommand): Boolean {
        if (spoken.startsWith("deep research") || spoken.startsWith("light research")) return false
        if (spoken.startsWith("research ") || spoken == "research" ||
            spoken.startsWith("study ") || spoken == "study" ||
            spoken.startsWith("do some research") || spoken.startsWith("i want to study ")
        ) {
            return true
        }
        return command.kind == ParsedCommand.Kind.STUDY && spoken.startsWith("study")
    }
}
