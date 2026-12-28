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

    fun cleanUtterance(raw: String): String {
        var text = raw.trim().replace(Regex("\\s+"), " ")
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
            else -> cleaned
        }
        return tidyQuery(extracted)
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
            else -> WikipediaReader.extractTopic(cleaned) ?: cleaned
        }
        return tidyQuery(extracted)
    }

    fun tidyQuery(raw: String): String {
        return raw.trim()
            .replace(Regex("(?i)\\bfrom\\s+(\\d{3,4}\\s+to\\s+\\d{3,4})"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
