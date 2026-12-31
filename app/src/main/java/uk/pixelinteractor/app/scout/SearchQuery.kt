package uk.pixelinteractor.app.scout

object SearchQuery {
    data class Built(
        val query: String,
        val spoken: String,
        val news: Boolean,
        val restrictive: Boolean,
        val topic: String
    )

    private val fillers = setOf(
        "the", "a", "an", "of", "in", "on", "for", "to", "and", "or", "is", "are", "was", "were",
        "what", "which", "who", "whom", "whose", "how", "why", "when", "where", "do", "does", "did",
        "please", "about", "some", "any", "me", "my", "i", "we", "you"
    )

    fun build(
        raw: String,
        preference: String = "",
        news: Boolean = false,
        lastQuery: String = "",
        extraExcludeSites: List<String> = emptyList(),
        extraWord: String = ""
    ): Built {
        val cleaned = LoopPunct.stripTerminators(raw)
        val operators = parseOperators(cleaned)
        var topic = operators.remainder
        topic = stripQuestionFraming(topic)
        topic = stripOpeners(topic)
        if (topic.isBlank() && lastQuery.isNotBlank() && operators.hasAny()) {
            topic = lastQuery
        }
        val preferenceWords = meaningful(preference).filter { word ->
            !topic.lowercase().split(Regex("\\s+")).contains(word)
        }
        val quotes = operators.quotes.distinct()
        val includes = operators.includes.distinct()
        val excludes = operators.excludes.distinct()
        val sites = operators.sites.distinct()
        val notSites = (operators.notSites + extraExcludeSites).distinct()
        val parts = mutableListOf<String>()
        if (topic.isNotBlank()) parts += topic
        quotes.forEach { parts += "\"$it\"" }
        includes.forEach { parts += if (it.contains(" ")) "\"$it\"" else "\"$it\"" }
        excludes.forEach { parts += if (it.contains(" ")) "-\"$it\"" else "-$it" }
        if (operators.pdf) parts += "filetype:pdf"
        sites.forEach { parts += "site:$it" }
        notSites.forEach { parts += "-site:$it" }
        if (operators.after != null) parts += "after:${operators.after}"
        if (operators.before != null) parts += "before:${operators.before}"
        if (operators.context.isNotBlank()) parts += operators.context
        preferenceWords.forEach { parts += it }
        if (extraWord.isNotBlank()) parts += extraWord
        val query = parts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        val spoken = listOf(topic, quotes.joinToString(" ") { "\"$it\"" }).filter { it.isNotBlank() }.joinToString(" ").ifBlank { query }
        val restrictive = operators.pdf || sites.isNotEmpty()
        return Built(query, spoken, news, restrictive, topic)
    }

    fun refine(last: Built, operatorRaw: String): Built {
        val extra = parseOperators(LoopPunct.stripTerminators(operatorRaw))
        val merged = build(
            listOf(last.topic, operatorRaw).filter { it.isNotBlank() }.joinToString(" "),
            news = last.news
        )
        return merged.copy(topic = last.topic.ifBlank { merged.topic }, spoken = last.spoken.ifBlank { merged.spoken })
            .let { built ->
                if (extra.remainder.isBlank() && extra.hasAny()) {
                    build(last.query + " " + operatorRaw, news = last.news).copy(topic = last.topic, spoken = last.spoken)
                } else built
            }
    }

    fun makeExact(last: Built): Built {
        val phrase = last.topic.ifBlank { last.spoken }.trim().trim('"')
        if (phrase.isBlank()) return last
        val quoted = if (last.query.contains("\"$phrase\"")) last.query else last.query.replace(phrase, "\"$phrase\"")
        return last.copy(query = quoted.replace(Regex("\\s+"), " ").trim())
    }

    fun withoutRestrictive(built: Built): Built {
        val query = built.query
            .replace(Regex("""\bfiletype:pdf\b"""), " ")
            .replace(Regex("""\bsite:\S+"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return built.copy(query = query, restrictive = false)
    }

    fun meaningful(raw: String): List<String> =
        LoopPunct.normal(raw).split(" ").filter { it.length > 2 && it !in fillers }

    data class Operators(
        val remainder: String,
        val quotes: List<String>,
        val includes: List<String>,
        val excludes: List<String>,
        val sites: List<String>,
        val notSites: List<String>,
        val pdf: Boolean,
        val after: Int?,
        val before: Int?,
        val context: String
    ) {
        fun hasAny(): Boolean =
            quotes.isNotEmpty() || includes.isNotEmpty() || excludes.isNotEmpty() ||
                sites.isNotEmpty() || notSites.isNotEmpty() || pdf || after != null || before != null ||
                context.isNotBlank()
    }

    fun parseOperators(raw: String): Operators {
        var text = " ${raw.trim()} "
        val quotes = mutableListOf<String>()
        val includes = mutableListOf<String>()
        val excludes = mutableListOf<String>()
        val sites = mutableListOf<String>()
        val notSites = mutableListOf<String>()
        var pdf = false
        var after: Int? = null
        var before: Int? = null
        var context = ""

        fun take(pattern: Regex, block: (MatchResult) -> Unit) {
            val found = pattern.findAll(text).toList()
            found.asReversed().forEach { match ->
                block(match)
                text = text.replaceRange(match.range, " ")
            }
        }

        fun takeSite(pattern: Regex, into: MutableList<String>) {
            val found = pattern.findAll(text).toList()
            found.asReversed().forEach { match ->
                val domain = domainOf(match.groupValues[1]) ?: return@forEach
                into += domain
                text = text.replaceRange(match.range, " ")
            }
        }

        take(Regex("""(?i)\b(?:quote|first quote|second quote|third quote|1st quote|2nd quote|3rd quote)\s+(.+?)\s+(?:unquote|end quote|end of quote)\b""")) {
            quotes += it.groupValues[1].trim()
        }
        take(Regex("""(?i)\bexact phrase\s+(.+?)\s+end phrase\b""")) {
            quotes += it.groupValues[1].trim()
        }
        take(Regex("""(?i)\bexact words\s+(.+?)(?=\s+(?:must include|exclude|from|since|before|after|pdf|only|on|from|not from|context|quote|exact)\b|$)""")) {
            quotes += it.groupValues[1].trim()
        }
        take(Regex("""(?i)\bmust include\s+(.+?)(?=\s+(?:must include|exclude|from|since|before|after|pdf|only|on|not from|context|quote|exact)\b|$)""")) {
            includes += it.groupValues[1].trim()
        }
        take(Regex("""(?i)\bexclude\s+(.+?)(?=\s+(?:must include|exclude|from|since|before|after|pdf|only|on|not from|context|quote|exact)\b|$)""")) {
            excludes += it.groupValues[1].trim()
        }
        take(Regex("""(?i)\b(?:from|between)\s+(19[9]\d|20\d{2})\s+(?:to|and)\s+(19[9]\d|20\d{2})\b""")) {
            after = it.groupValues[1].toInt()
            before = it.groupValues[2].toInt() + 1
        }
        take(Regex("""(?i)\b(?:since|after)\s+(19[9]\d|20\d{2})\b""")) {
            after = it.groupValues[1].toInt()
        }
        take(Regex("""(?i)\bbefore\s+(19[9]\d|20\d{2})\b""")) {
            before = it.groupValues[1].toInt()
        }
        take(Regex("""(?i)\b(?:pdf only|only pdfs?|pdf files)\b""")) {
            pdf = true
        }
        takeSite(Regex("""(?i)\bnot from\s+(.+?)(?=\s+(?:must include|exclude|since|before|after|pdf only|only pdf|context)\b|$)"""), notSites)
        takeSite(Regex("""(?i)\bonly on\s+(.+?)(?=\s+(?:must include|exclude|since|before|after|pdf only|only pdf|context)\b|$)"""), sites)
        takeSite(Regex("""(?i)\b(?:from|on)\s+((?:project gutenberg|stanford encyclopedia of philosophy|library of congress|internet archive|british library|national archives|nature dot com|[a-z0-9-]+(?:\s+dot\s+[a-z0-9-]+)+|wikipedia|wiki|gutenberg|britannica|bbc|jstor|pubmed|arxiv|rnib|loc|youtube))\b"""), sites)
        take(Regex("""(?i)\bcontext\s+(.+?)(?=\s+(?:must include|exclude|from|since|before|after|pdf|only|on|not from|context)\b|$)""")) {
            context = it.groupValues[1].trim()
        }

        val remainder = text.replace(Regex("\\s+"), " ").trim()
        return Operators(remainder, quotes, includes, excludes, sites, notSites, pdf, after, before, context)
    }

    fun isStandaloneOperator(raw: String): Boolean {
        val text = LoopPunct.stripTerminators(raw).lowercase().trim()
        if (text.isBlank()) return false
        if (text == "pdf only" || text == "only pdf" || text == "only pdfs" || text == "pdf files") return true
        if (text == "make it exact") return true
        return Regex("""^(?:must include|exclude|from|since|before|after|on|from|not from|only on|context|quote|exact words|exact phrase)\b""").containsMatchIn(text)
    }

    fun isImmediateRefine(raw: String): Boolean {
        val text = LoopPunct.stripTerminators(raw).lowercase().trim()
        return text == "pdf only" || text == "only pdf" || text == "only pdfs" || text == "pdf files" || text == "make it exact"
    }

    private fun stripQuestionFraming(raw: String): String {
        var text = raw.trim()
        val leads = listOf(
            "i want to know about", "i want to know", "i would like to know about", "i would like to know",
            "tell me about", "please tell me about", "can you tell me about", "how did", "how do", "how does",
            "what is", "what are", "please", "some"
        )
        var changed = true
        while (changed) {
            changed = false
            for (lead in leads) {
                if (text.equals(lead, true)) return ""
                if (text.lowercase().startsWith("$lead ")) {
                    text = text.substring(lead.length).trim()
                    changed = true
                }
            }
        }
        text = text.replace(Regex("""(?i)^(is|are|was|were)\s+(.+?)\s+(good|bad|useful|true|safe)$"""), "$2")
        text = text.replace(Regex("""(?i)^why\s+(?:is|are|was|were)\s+(.+?)\s+so\s+\w+$"""), "$1")
        text = text.replace(Regex("""(?i)^(?:what|who|where|when|why|how)\s+(?:is|are|was|were|do|does|did)\s+"""), "")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    private fun stripOpeners(raw: String): String {
        var text = raw.trim()
        val openers = listOf("short search", "lengthy search", "short curator", "lengthy curator", "short news", "lengthy news", "short entertainment", "lengthy entertainment", "search", "curator", "news", "entertainment", "short", "lengthy")
        for (opener in openers) {
            if (text.equals(opener, true)) return ""
            if (text.lowercase().startsWith("$opener ")) {
                text = text.substring(opener.length).trim()
                break
            }
        }
        return text.trim().trimStart(',').trim()
    }

    private fun domainOf(raw: String): String? {
        val named = ScoutSites.find(raw).firstOrNull()?.domain
        if (named != null) return named
        val spoken = raw.lowercase().replace(" dot ", ".").replace(" ", "")
        if (spoken.contains(".")) return spoken.removePrefix("www.")
        return null
    }
}
