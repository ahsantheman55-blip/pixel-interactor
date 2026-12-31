package uk.pixelinteractor.app.research

object RequestCleaner {
    private val fillers = listOf(
        "i want you to",
        "i would like you to",
        "could you please",
        "can you please",
        "would you please",
        "i want to",
        "could you",
        "can you",
        "would you",
        "please",
        "do a",
        "for me"
    )

    private val topicPrefixes = listOf(
        "i want you to search for",
        "i would like you to search for",
        "i want to explore",
        "i want to search for",
        "i want to look up",
        "i want to find",
        "i want to know about",
        "can you find me",
        "can you find",
        "can you search for",
        "can you look up",
        "could you find",
        "could you search for",
        "could you look up",
        "would you find",
        "tell me about",
        "tell me more about",
        "search wikipedia for",
        "wikipedia search for",
        "search youtube for",
        "youtube search for",
        "search on youtube for",
        "search the web for",
        "web search for",
        "look up",
        "look for",
        "find me",
        "find out about",
        "search for",
        "search about",
        "read about",
        "what is",
        "what's",
        "whats",
        "who is",
        "who was",
        "what are",
        "explore",
        "do some research on",
        "do some research about",
        "do some research",
        "i want to study",
        "research on",
        "research about",
        "research",
        "study",
        "find",
        "search"
    ).sortedByDescending { it.length }

    private val wikiMentions = Regex("""\b(?:wiki\s*pedia(?:n)?|wikipedian)\b""", RegexOption.IGNORE_CASE)
    private val youtubeMentions = Regex("""\b(?:you\s*tube|youtube)\b""", RegexOption.IGNORE_CASE)

    private val keywordStop = setOf(
        "a", "an", "the", "of", "in", "on", "for", "to", "and", "or", "is", "are", "was", "were",
        "be", "been", "being", "do", "does", "did", "how", "why", "when", "where", "which", "that",
        "this", "these", "those", "with", "from", "about", "into", "over", "after", "before",
        "me", "my", "i", "you", "we", "it", "its", "as", "at", "by", "if", "so", "than", "then",
        "please", "watson", "some", "any", "just", "really",
        "what", "whats", "who", "whom", "whose"
    )

    private val bareSearchPrompts = setOf(
        "search", "search for", "look up", "look for", "find", "find me", "tell me about",
        "tell me", "explore", "what is", "what's", "whats", "who is", "read about",
        "can you find", "can you search", "please search", "please look up"
    )

    fun cleanUtterance(raw: String): String {
        var text = raw.trim().replace(Regex("\\s+"), " ")
        text = stripLeadingWatson(text)
        var changed = true
        while (changed) {
            changed = false
            val lower = text.lowercase()
            for (filler in fillers) {
                when {
                    lower == filler -> return ""
                    lower.startsWith("$filler ") -> {
                        text = text.substring(filler.length).trim()
                        changed = true
                    }
                    lower.endsWith(" $filler") -> {
                        text = text.substring(0, text.length - filler.length).trim()
                        changed = true
                    }
                }
            }
        }
        return text
    }

    fun prepareHeard(raw: String): String {
        return cleanUtterance(raw).ifBlank { raw.trim() }
    }

    fun mentionsWikipedia(raw: String): Boolean = wikiMentions.containsMatchIn(raw)

    fun mentionsYoutube(raw: String): Boolean = youtubeMentions.containsMatchIn(raw)

    fun isWikiHome(raw: String): Boolean {
        val text = spokenForm(raw)
        if (text in setOf(
                "wikipedia", "wiki pedia", "wikipedian", "go on wikipedia", "go to wikipedia",
                "open wikipedia", "go on wiki pedia", "open wiki pedia"
            )
        ) {
            return true
        }
        return mentionsWikipedia(text) && topicFrom(raw).isBlank()
    }

    fun isYoutubeHome(raw: String): Boolean {
        val text = spokenForm(raw)
        if (text in setOf("youtube", "you tube", "open youtube", "go to youtube", "search youtube")) {
            return true
        }
        return mentionsYoutube(text) && topicFrom(raw).isBlank()
    }

    fun isBareSearchPrompt(raw: String): Boolean {
        val text = spokenForm(cleanUtterance(raw).ifBlank { raw })
        return text in bareSearchPrompts || (topicFrom(raw).isBlank() && text.split(" ").all { word ->
            word in setOf("search", "for", "look", "up", "find", "me", "tell", "about", "explore", "please", "watson", "can", "you")
        } && text.isNotBlank())
    }

    fun topicFrom(raw: String): String {
        var text = cleanUtterance(raw)
        text = stripMentions(text)
        text = stripTopicPrefixes(text)
        text = text.replace(Regex("(?i)\\b(?:on|from|about)\\s*$"), "").trim()
        return tidyQuery(text.trim(' ', ',', '.', '?', '!'))
    }

    fun wikiQuery(raw: String): String {
        val cleaned = cleanUtterance(raw)
        val lower = cleaned.lowercase()
        val extracted = when {
            lower.startsWith("wikipedia search for ") -> cleaned.substring(21)
            lower.startsWith("search wikipedia for ") -> cleaned.substring(21)
            lower.startsWith("go on wikipedia about ") -> cleaned.substring(22)
            lower.startsWith("go to wikipedia about ") -> cleaned.substring(22)
            lower.contains(" on wikipedia") -> cleaned.replace(Regex("(?i)\\s+on wikipedia$"), "")
                .replace(Regex("(?i)^(look up|read about|find)\\s+"), "")
            else -> WikipediaReader.extractTopic(cleaned) ?: topicFrom(cleaned).ifBlank { cleaned }
        }
        val topic = topicFrom(extracted).ifBlank { tidyQuery(stripMentions(extracted)) }
        return if (isWikiHome(raw) || topic.lowercase() in setOf("wikipedia", "wiki pedia", "wikipedian")) "" else topic
    }

    fun youtubeQuery(raw: String): String {
        val cleaned = cleanUtterance(raw)
        val lower = cleaned.lowercase()
        val extracted = when {
            lower.startsWith("youtube search for ") -> cleaned.substring(19)
            lower.startsWith("youtube search ") -> cleaned.substring(15)
            lower.startsWith("search youtube for ") -> cleaned.substring(19)
            lower.startsWith("search on youtube for ") -> cleaned.substring(22)
            lower.startsWith("find ") && lower.endsWith(" on youtube") ->
                cleaned.substring(5, cleaned.length - 11)
            else -> topicFrom(cleaned).ifBlank { cleaned }
        }
        val topic = topicFrom(extracted).ifBlank { tidyQuery(stripMentions(extracted)) }
        return if (isYoutubeHome(raw)) "" else topic
    }

    fun wikiTopic(raw: String): String = wikiQuery(raw)

    fun youtubeTopic(raw: String): String = youtubeQuery(raw)

    fun keywords(raw: String): String {
        val words = tidyQuery(raw).lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in keywordStop && (it.length > 1 || it.any(Char::isDigit)) }
        return words.joinToString(" ").ifBlank { tidyQuery(raw) }
    }

    fun tidyQuery(raw: String): String {
        return raw.trim()
            .replace(Regex("(?i)\\bfrom\\s+(\\d{3,4}\\s+to\\s+\\d{3,4})"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stripLeadingWatson(raw: String): String {
        var text = raw.trim()
        while (text.lowercase().startsWith("watson ") || text.equals("watson", true)) {
            text = if (text.equals("watson", true)) "" else text.substring(6).trim().trimStart(',', ' ')
        }
        return text
    }

    private fun stripMentions(raw: String): String {
        return raw.replace(wikiMentions, " ")
            .replace(youtubeMentions, " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', ',', '.', '?', '!')
    }

    private fun stripTopicPrefixes(raw: String): String {
        var text = raw.trim()
        var changed = true
        while (changed && text.isNotBlank()) {
            changed = false
            val lower = text.lowercase()
            for (prefix in topicPrefixes) {
                when {
                    lower == prefix -> return ""
                    lower.startsWith("$prefix ") -> {
                        text = text.substring(prefix.length).trim()
                        changed = true
                        break
                    }
                }
            }
        }
        return text
    }

    private fun spokenForm(raw: String): String {
        return raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
