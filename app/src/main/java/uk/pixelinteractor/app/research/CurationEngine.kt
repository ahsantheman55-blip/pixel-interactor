package uk.pixelinteractor.app.research

object CurationEngine {
    data class Filters(
        val query: String,
        val mustInclude: List<String> = emptyList(),
        val mustExclude: List<String> = emptyList(),
        val highQuality: Boolean = false
    )

    data class Item(
        val title: String,
        val snippet: String = "",
        val url: String = "",
        val channel: String = "",
        val duration: String = "",
        val source: String = ""
    ) {
        fun hay(): String = "$title $snippet $url $channel $duration $source".lowercase()
    }

    data class Outcome(
        val items: List<Item>,
        val spokenEmpty: String = ""
    )

    fun parse(raw: String): Filters {
        var text = raw.trim()
        val include = mutableListOf<String>()
        val exclude = mutableListOf<String>()
        var highQuality = false
        val includeRegex = Regex("""(?i)(?:must include|only keep ones with|only keep|keep ones with)\s+([^,]+)""")
        val excludeRegex = Regex("""(?i)(?:must exclude|skip|exclude)\s+([^,]+)""")
        includeRegex.findAll(text).forEach { include += it.groupValues[1].trim() }
        excludeRegex.findAll(text).forEach { exclude += it.groupValues[1].trim() }
        if (text.contains("high quality", ignoreCase = true)) highQuality = true
        text = text
            .replace(includeRegex, " ")
            .replace(excludeRegex, " ")
            .replace(Regex("(?i),?\\s*high quality"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', ',', '.')
        return Filters(text, include.filter { it.isNotBlank() }, exclude.filter { it.isNotBlank() }, highQuality)
    }

    fun followUp(raw: String): Filters? {
        val text = raw.lowercase().trim()
        if (text == "loosen filter" || text == "loosen the filter") {
            return Filters(query = "", mustInclude = emptyList(), mustExclude = emptyList(), highQuality = false)
        }
        val parsed = parse(raw)
        val looksLikeFilter = text.startsWith("must include") ||
            text.startsWith("must exclude") ||
            text.startsWith("only keep") ||
            text.startsWith("skip ") ||
            text == "high quality" ||
            text.startsWith("skip shorts")
        return if (looksLikeFilter) parsed else null
    }

    fun apply(items: List<Item>, filters: Filters, rules: RuleBook, keep: Int = 10): Outcome {
        val avoided = items.filterNot { rules.isAvoided(it.url) }
        val filtered = avoided.filter { item ->
            val hay = item.hay()
            filters.mustInclude.all { hay.contains(it.lowercase()) } &&
                filters.mustExclude.none { hay.contains(it.lowercase()) }
        }
        if (filtered.isEmpty() && items.isNotEmpty()) {
            val term = (filters.mustInclude + filters.mustExclude).firstOrNull() ?: "that filter"
            return Outcome(emptyList(), "None of the results matched $term. Say loosen filter to hear the full list.")
        }
        val ranked = filtered.sortedByDescending { score(it, filters, rules) }.take(keep)
        return Outcome(ranked)
    }

    fun score(item: Item, filters: Filters, rules: RuleBook): Int {
        var score = 0
        if (rules.isTrusted(item.url)) score += 8
        val hay = item.hay()
        if (filters.highQuality) {
            listOf("remastered", "complete", " hd", "hi-res", "hi res", "official", "university", "lecture").forEach {
                if (hay.contains(it.trim())) score += 4
            }
            listOf("deutsche grammophon", "decca", "warner classics", "bbc", "royal academy").forEach {
                if (hay.contains(it)) score += 5
            }
            if (durationSeconds(item.duration) >= 600) score += 4
            if (hay.contains("shorts") || hay.contains("midi") || hay.contains("synthesizer") || hay.contains("phone")) score -= 10
        }
        filters.mustInclude.forEach { if (hay.contains(it.lowercase())) score += 3 }
        return score
    }

    fun durationSeconds(duration: String): Int {
        val parts = duration.split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> 0
        }
    }
}
