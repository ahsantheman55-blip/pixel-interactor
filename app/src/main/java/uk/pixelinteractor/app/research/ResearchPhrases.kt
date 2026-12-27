package uk.pixelinteractor.app.research

object ResearchPhrases {
    fun looksLikeResearch(text: String): Boolean {
        val value = text.lowercase()
        if (value.isBlank()) return false
        val cues = listOf(
            "research", "introduction", "shortlist", "accessible", "find a", "find me",
            "look up", "tell me about", "what are", "what is the earliest", "earliest",
            "curate", "curated", "resources on", "resources about", "list of",
            "search the internet", "on the internet", "go online", "academic",
            "archaeolog", "pottery", "gutenberg", "youtube videos", "institutions",
            "varied resources", "interesting"
        )
        return cues.any { value.contains(it) }
    }

    fun looksLikeListRecall(text: String): Boolean {
        val value = text.lowercase()
        return value.contains("recall") && value.contains("list") ||
            value.startsWith("the ") && value.endsWith(" list") ||
            value.contains("saved list") ||
            value.startsWith("open the ") && value.contains("list") ||
            value.startsWith("recall the ")
    }

    fun looksLikeDayRecall(text: String): Boolean {
        val value = text.lowercase()
        return value.contains("where do things stand") ||
            value.contains("where things stand") ||
            value.contains("what did we do today") ||
            value.contains("today's conversation") ||
            value.contains("todays conversation") ||
            value.contains("day context") ||
            value.contains("recall today") ||
            value.contains("recall the day") ||
            value == "where are we" ||
            value.contains("without ringing grok")
    }

    fun looksLikeWeekRecall(text: String): Boolean {
        val value = text.lowercase()
        return value.contains("this week") ||
            value.contains("earlier day") ||
            value.contains("yesterday") && (value.contains("research") || value.contains("stand") || value.contains("recall")) ||
            value.contains("last week")
    }

    fun looksLikeProjectRecall(text: String): Boolean {
        val value = text.lowercase()
        return value.contains("ongoing project") ||
            value.contains("where does") && value.contains("stand") ||
            value.contains("where is the") && value.contains("project") ||
            value.startsWith("recall the ") && value.contains("project") ||
            value.contains("project stand")
    }
}
