package uk.pixelinteractor.app.scout

object ScoutRouter {
    data class Dates(
        val from: Int? = null,
        val to: Int? = null,
        val since: Boolean = false,
        val after: Boolean = false,
        val before: Boolean = false
    ) {
        fun present(): Boolean = from != null || to != null
    }

    data class Route(
        val engine: String?,
        val core: String,
        val quotes: List<String>,
        val include: List<String>,
        val exclude: List<String>,
        val dates: Dates,
        val context: String,
        val contextKeywords: String
    ) {
        fun hasCore(): Boolean = core.isNotBlank() || quotes.isNotEmpty()
        fun hasHoldable(): Boolean =
            engine != null || include.isNotEmpty() || exclude.isNotEmpty() || dates.present() || context.isNotBlank()
        fun holdOnly(): Boolean = hasHoldable() && !hasCore()
        fun familyPresent(): Boolean = hasHoldable()
    }

    private data class Marker(
        val start: Int,
        val end: Int,
        val family: String,
        val kind: String,
        val engine: String? = null,
        val payload: String = ""
    )

    private val engineNames = listOf(
        "duck duck go" to "DuckDuckGo",
        "duckduckgo" to "DuckDuckGo",
        "open alex" to "OpenAlex",
        "openalex" to "OpenAlex",
        "google" to "Google",
        "brave" to "Brave",
        "mojeek" to "Mojeek",
        "bing" to "Bing"
    ).sortedByDescending { it.first.length }

    private val engineVerbs = listOf(
        "switch to", "search on", "search with", "search", "pick", "choose", "select", "use", "try"
    ).sortedByDescending { it.length }

    private val negativeCriteria = listOf(
        "it must not include", "it must not have", "must not include", "must not have",
        "mustn't include", "mustn't have", "mustnt include", "mustnt have", "must exclude", "exclude"
    ).sortedByDescending { it.length }

    private val positiveCriteria = listOf(
        "only keep ones with", "narrow down to", "narrow it to", "only include", "must include",
        "it must include", "must have", "only keep", "narrow to", "criteria:", "criteria"
    ).sortedByDescending { it.length }

    private val contextMarkers = listOf(
        "bearing in mind", "keeping in mind", "for context", "with context", "as background",
        "background", "context"
    ).sortedByDescending { it.length }

    private val fillers = Regex(
        """\b(?:please|next|for the next search|command\s+(?:one|two|three|four|five|six|seven|eight|nine|ten|\d+)|number\s+(?:one|two|three|four|five|six|seven|eight|nine|ten|\d+))\b"""
    )

    fun parse(raw: String): Route {
        val quoted = ScoutGate.parseQuotes(raw)
        val plain = quoted.plain
        val lower = plain.lowercase()
        val markers = mutableListOf<Marker>()
        findEngine(lower)?.let { markers += it }
        markers += findDates(lower)
        markers += findPhrases(lower, negativeCriteria, "criteria", "exclude")
        markers += findPhrases(lower, positiveCriteria, "criteria", "include")
        markers += findPhrases(lower, contextMarkers, "context", "context")
        val kept = resolve(markers)
        val include = mutableListOf<String>()
        val exclude = mutableListOf<String>()
        var dates = Dates()
        val contextBits = mutableListOf<String>()
        var engine: String? = null
        val consumed = BooleanArray(plain.length)
        for (i in kept.indices) {
            val marker = kept[i]
            val stop = kept.getOrNull(i + 1)?.start ?: plain.length
            for (p in marker.start until marker.end.coerceAtMost(plain.length)) consumed[p] = true
            when (marker.family) {
                "engine" -> engine = marker.engine
                "context" -> {
                    val payload = plain.substring(marker.end, stop).trim(' ', ',', '.', ';', ':')
                    mark(consumed, marker.end, stop)
                    if (payload.isNotBlank()) contextBits += payload
                }
                "criteria" -> {
                    if (marker.kind == "date") {
                        dates = mergeDates(dates, marker)
                        if (marker.payload.isNotBlank()) {
                            // years already stored on the marker payload
                        }
                    } else {
                        val payload = plain.substring(marker.end, stop).trim(' ', ',', '.', ';', ':')
                        mark(consumed, marker.end, stop)
                        if (payload.isNotBlank()) {
                            if (marker.kind == "exclude") exclude += payload else include += payload
                        }
                    }
                }
            }
        }
        val leftover = buildString {
            for (i in plain.indices) if (!consumed[i]) append(plain[i]) else append(' ')
        }
        val core = cleanCore(leftover)
        val context = contextBits.joinToString(" ").trim()
        return Route(
            engine = engine,
            core = core,
            quotes = quoted.quotes,
            include = include,
            exclude = exclude,
            dates = dates,
            context = context,
            contextKeywords = meaningful(context).joinToString(" ")
        )
    }

    fun isFamilyCommand(raw: String): Boolean = parse(raw).familyPresent()

    fun engineChoice(raw: String): String? = parse(raw).engine

    fun startSpeech(engine: String, query: String, chosenNonDefault: Boolean): String {
        return if (chosenNonDefault && engine != "Google") "Searching $engine for $query."
        else "Searching for $query."
    }

    fun quotedTerm(term: String): String {
        val clean = term.trim().trim('"')
        return if (clean.isBlank()) "" else "\"$clean\""
    }

    fun assembleQuery(core: String, quotes: List<String>, include: List<String>, contextKeywords: String): String {
        val quotedUser = quotes.joinToString(" ") { quotedTerm(it) }
        val quotedInclude = include.joinToString(" ") { quotedTerm(it) }
        return listOf(core, quotedUser, quotedInclude, contextKeywords).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    fun webEngineQuery(base: String, exclude: List<String>, dates: Dates, engine: String, subject: String): String {
        val minus = exclude.joinToString(" ") { term ->
            val clean = term.trim().replace("\"", "")
            if (clean.contains(" ")) "-\"$clean\"" else "-$clean"
        }
        val years = when (engine) {
            "Google" -> googleDates(dates)
            "OpenAlex" -> ""
            else -> yearWords(dates)
        }
        val suffix = if (subject.isBlank()) "" else "best free $subject materials"
        return listOf(base, minus, years, suffix).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    fun googleDates(dates: Dates): String {
        if (!dates.present()) return ""
        val parts = mutableListOf<String>()
        when {
            dates.from != null && dates.to != null && dates.from == dates.to -> {
                parts += "after:${dates.from}"
                parts += "before:${dates.from + 1}"
            }
            dates.from != null && dates.to != null -> {
                parts += "after:${dates.from}"
                parts += "before:${dates.to + 1}"
            }
            dates.before && dates.to != null -> parts += "before:${dates.to}"
            dates.after && dates.from != null -> parts += "after:${dates.from}"
            dates.since && dates.from != null -> parts += "after:${dates.from}"
            dates.from != null -> parts += "after:${dates.from}"
            dates.to != null -> parts += "before:${dates.to}"
        }
        return parts.joinToString(" ")
    }

    fun openAlexFilter(dates: Dates): String {
        if (!dates.present()) return ""
        return when {
            dates.from != null && dates.to != null -> "publication_year:${dates.from}-${dates.to}"
            dates.before && dates.to != null -> "publication_year:<${dates.to}"
            dates.after && dates.from != null -> "publication_year:>${dates.from}"
            dates.since && dates.from != null -> "publication_year:>${dates.from - 1}"
            dates.from != null -> "publication_year:>${dates.from - 1}"
            dates.to != null -> "publication_year:<${dates.to}"
            else -> ""
        }
    }

    fun yearWords(dates: Dates): String {
        if (!dates.present()) return ""
        return listOfNotNull(dates.from, dates.to).distinct().joinToString(" ")
    }

    private fun findEngine(lower: String): Marker? {
        var best: Marker? = null
        for (verb in engineVerbs) {
            var from = 0
            while (true) {
                val at = indexOfWords(lower, verb, from) ?: break
                val afterVerb = skipSpace(lower, at + verb.length)
                for ((name, engine) in engineNames) {
                    if (lower.startsWith(name, afterVerb) && wordEnd(lower, afterVerb + name.length)) {
                        val marker = Marker(at, afterVerb + name.length, "engine", "engine", engine)
                        if (best == null || marker.start < best.start) best = marker
                        break
                    }
                }
                from = at + 1
            }
        }
        return best
    }

    private fun findDates(lower: String): List<Marker> {
        val found = mutableListOf<Marker>()
        val year = """(1[0-9]{3}|20[0-9]{2})"""
        val patterns = listOf(
            Regex("""\bfrom\s+$year\s+to\s+$year\b""") to "range",
            Regex("""\bbetween\s+$year\s+and\s+$year\b""") to "range",
            Regex("""\b(?:date range|dated|published)\s+(?:from\s+)?$year(?:\s+to\s+$year)?\b""") to "dated",
            Regex("""\bsince\s+$year\b""") to "since",
            Regex("""\bbefore\s+$year\b""") to "before",
            Regex("""\bafter\s+$year\b""") to "after"
        )
        for ((pattern, kind) in patterns) {
            pattern.findAll(lower).forEach { match ->
                found += Marker(match.range.first, match.range.last + 1, "criteria", "date", payload = "$kind:${match.value}")
            }
        }
        return found
    }

    private fun findPhrases(lower: String, phrases: List<String>, family: String, kind: String): List<Marker> {
        val found = mutableListOf<Marker>()
        for (phrase in phrases) {
            var from = 0
            while (true) {
                val at = if (phrase.endsWith(":")) {
                    val idx = lower.indexOf(phrase, from)
                    if (idx < 0) null else idx
                } else indexOfWords(lower, phrase, from)
                if (at == null) break
                found += Marker(at, at + phrase.length, family, kind)
                from = at + 1
            }
        }
        return found
    }

    private fun resolve(markers: List<Marker>): List<Marker> {
        val ordered = markers.sortedWith(compareBy<Marker> { it.start }.thenByDescending { it.end - it.start })
        val kept = mutableListOf<Marker>()
        for (marker in ordered) {
            if (kept.any { marker.start < it.end && marker.end > it.start }) continue
            kept += marker
        }
        return kept.sortedBy { it.start }
    }

    private fun mergeDates(current: Dates, marker: Marker): Dates {
        val payload = marker.payload
        val years = Regex("""(1[0-9]{3}|20[0-9]{2})""").findAll(payload).map { it.value.toInt() }.toList()
        return when {
            payload.startsWith("range") || payload.startsWith("dated") && years.size >= 2 ->
                Dates(from = years.minOrNull(), to = years.maxOrNull())
            payload.startsWith("dated") && years.size == 1 -> Dates(from = years[0], to = years[0])
            payload.startsWith("since") -> Dates(from = years.firstOrNull(), since = true)
            payload.startsWith("after") -> Dates(from = years.firstOrNull(), after = true)
            payload.startsWith("before") -> Dates(to = years.firstOrNull(), before = true)
            else -> current
        }
    }

    private fun cleanCore(raw: String): String {
        var text = fillers.replace(raw.lowercase(), " ")
        text = text.replace(Regex("""\b(?:to find|for)\b"""), " ")
        text = text.replace(Regex("[^a-z0-9' ]"), " ").replace(Regex("\\s+"), " ").trim()
        return text
    }

    private fun meaningful(text: String): List<String> {
        val stop = setOf("a", "an", "the", "of", "to", "for", "and", "or", "in", "on", "about", "please")
        return text.lowercase().replace(Regex("[^a-z0-9' ]"), " ").split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in stop }
    }

    private fun mark(consumed: BooleanArray, start: Int, end: Int) {
        for (i in start until end.coerceAtMost(consumed.size)) consumed[i] = true
    }

    private fun skipSpace(text: String, from: Int): Int {
        var i = from
        while (i < text.length && !text[i].isLetterOrDigit()) i++
        return i
    }

    private fun wordEnd(text: String, end: Int): Boolean =
        end >= text.length || !text[end].isLetterOrDigit()

    private fun indexOfWords(text: String, phrase: String, from: Int = 0): Int? {
        var start = from
        while (true) {
            val at = text.indexOf(phrase, start)
            if (at < 0) return null
            val beforeOk = at == 0 || !text[at - 1].isLetterOrDigit()
            val end = at + phrase.length
            val afterOk = end >= text.length || !text[end].isLetterOrDigit()
            if (beforeOk && afterOk) return at
            start = at + 1
        }
    }
}
