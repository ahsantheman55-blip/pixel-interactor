package uk.pixelinteractor.app.research

object CurationEngine {
    data class Filters(
        val query: String,
        val mustInclude: List<String> = emptyList(),
        val mustExclude: List<String> = emptyList(),
        val highQuality: Boolean = false,
        val parseError: String = ""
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

    data class Drop(val title: String, val reason: String)

    data class Outcome(
        val items: List<Item>,
        val dropped: List<Drop> = emptyList(),
        val spokenEmpty: String = "",
        val report: String = ""
    )

    private data class Trigger(val phrase: String, val exclude: Boolean)

    private val triggers = listOf(
        Trigger("it must not include", true),
        Trigger("it must not have", true),
        Trigger("must not include", true),
        Trigger("must not have", true),
        Trigger("mustn't include", true),
        Trigger("mustn't have", true),
        Trigger("mustnt include", true),
        Trigger("mustnt have", true),
        Trigger("must exclude", true),
        Trigger("skip", true),
        Trigger("it must include", false),
        Trigger("must include", false),
        Trigger("must have", false),
        Trigger("only keep ones with", false),
        Trigger("only keep", false)
    )

    fun parse(raw: String): Filters {
        val text = raw.trim()
        val lower = text.lowercase()
        val hits = mutableListOf<Triple<Int, Int, Boolean>>()
        for (trigger in triggers) {
            var from = 0
            while (true) {
                val at = indexOfPhrase(lower, trigger.phrase, from)
                if (at < 0) break
                val end = at + trigger.phrase.length
                val overlaps = hits.any { at < it.second && end > it.first }
                if (!overlaps) hits += Triple(at, end, trigger.exclude)
                from = at + 1
            }
        }
        hits.sortBy { it.first }
        if (hits.isEmpty()) {
            val highQuality = lower.contains("high quality")
            val query = text.replace(Regex("(?i),?\\s*high quality"), " ").replace(Regex("\\s+"), " ").trim(' ', ',', '.')
            return Filters(query, highQuality = highQuality)
        }
        val include = mutableListOf<String>()
        val exclude = mutableListOf<String>()
        for (i in hits.indices) {
            val start = hits[i].second
            val end = hits.getOrNull(i + 1)?.first ?: text.length
            val terms = text.substring(start, end)
                .replace(Regex("(?i),?\\s*high quality"), " ")
                .trim(' ', ',', '.', ';')
            if (terms.isBlank()) {
                return Filters(text, parseError = "A filter trigger had no words after it.")
            }
            if (hits[i].third) exclude += terms else include += terms
        }
        var query = text.substring(0, hits.first().first)
            .replace(Regex("(?i),?\\s*high quality"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', ',', '.')
        val highQuality = lower.contains("high quality")
        return Filters(query, include, exclude, highQuality)
    }

    fun followUp(raw: String): Filters? {
        val text = raw.lowercase().trim()
        if (text == "skip this" || text == "skip") return null
        if (text == "loosen filter" || text == "loosen the filter") {
            return Filters(query = "", parseError = "Filters stay in force. I will not loosen them unless you give a new search.")
        }
        val parsed = parse(raw)
        val looksLikeFilter = triggers.any { startsWithPhrase(text, it.phrase) } ||
            startsWithPhrase(text, "skip") ||
            text == "high quality"
        return if (looksLikeFilter || parsed.parseError.isNotBlank()) parsed else null
    }

    internal fun indexOfPhrase(text: String, phrase: String, from: Int = 0): Int {
        var start = from
        while (true) {
            val at = text.indexOf(phrase, start)
            if (at < 0) return -1
            val beforeOk = at == 0 || !text[at - 1].isLetterOrDigit()
            val end = at + phrase.length
            val afterOk = end >= text.length || !text[end].isLetterOrDigit()
            if (beforeOk && afterOk) return at
            start = at + 1
        }
    }

    private fun startsWithPhrase(text: String, phrase: String): Boolean {
        if (!text.startsWith(phrase)) return false
        return text.length == phrase.length || !text[phrase.length].isLetterOrDigit()
    }

    fun apply(items: List<Item>, filters: Filters, rules: RuleBook, keep: Int = 10): Outcome {
        val dropped = mutableListOf<Drop>()
        val kept = mutableListOf<Item>()
        for (item in items) {
            when {
                rules.isAvoided(item.url) -> dropped += Drop(item.title, "avoided site")
                filters.mustInclude.any { !item.hay().contains(it.lowercase()) } -> {
                    val missing = filters.mustInclude.first { !item.hay().contains(it.lowercase()) }
                    dropped += Drop(item.title, "missing $missing")
                }
                filters.mustExclude.any { item.hay().contains(it.lowercase()) } -> {
                    val hit = filters.mustExclude.first { item.hay().contains(it.lowercase()) }
                    dropped += Drop(item.title, "contains $hit")
                }
                else -> kept += item
            }
        }
        val ranked = kept.sortedByDescending { score(it, filters, rules) }.take(keep)
        val report = buildString {
            append("Kept ${ranked.size}.")
            if (dropped.isNotEmpty()) {
                append(" Dropped ${dropped.size}: ")
                append(dropped.take(6).joinToString("; ") { "${it.title} because ${it.reason}" })
                append(".")
            }
        }
        if (ranked.isEmpty() && items.isNotEmpty()) {
            val reason = dropped.firstOrNull()?.reason ?: "the filters"
            return Outcome(
                emptyList(),
                dropped,
                "I am stuck. None of the results passed the filters. First drop: $reason. The filters stay in force.",
                report
            )
        }
        return Outcome(ranked, dropped, report = report)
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
