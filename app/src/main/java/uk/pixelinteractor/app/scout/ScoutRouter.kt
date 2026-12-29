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
        val contextKeywords: String,
        val navigation: Boolean = false,
        val collection: Boolean = false,
        val sites: List<ScoutSites.Site> = emptyList()
    ) {
        fun hasCore(): Boolean = topicRemains(core) || quotes.isNotEmpty()
        fun hasHoldable(): Boolean =
            engine != null || include.isNotEmpty() || exclude.isNotEmpty() || dates.present() || context.isNotBlank()
        fun holdOnly(): Boolean = hasHoldable() && !hasCore()
        fun familyPresent(): Boolean = hasHoldable()
        fun engineOnlyHold(): Boolean = engine != null && holdOnly() && include.isEmpty() && exclude.isEmpty() && !dates.present() && context.isBlank()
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
        "majestic search engine" to "Mojeek",
        "duck duck go" to "DuckDuckGo",
        "duckduckgo" to "DuckDuckGo",
        "open a lex" to "OpenAlex",
        "openalytics" to "OpenAlex",
        "open alex" to "OpenAlex",
        "openalex" to "OpenAlex",
        "mo jeek" to "Mojeek",
        "mojeek's" to "Mojeek",
        "mojeeks" to "Mojeek",
        "mojeek" to "Mojeek",
        "majik" to "Mojeek",
        "mojic" to "Mojeek",
        "google" to "Google",
        "brave" to "Brave",
        "bing" to "Bing"
    ).sortedByDescending { it.first.length }

    private val engineVerbs = listOf(
        "switch engine to", "specify engine", "search on", "search with", "switch to",
        "specify", "search", "engine", "pick", "choose", "select", "use", "try"
    ).sortedByDescending { it.length }

    private val negativeCriteria = listOf(
        "it must not include", "it must not have", "must not include", "must not have",
        "mustn't include", "mustn't have", "mustnt include", "mustnt have", "must exclude", "exclude"
    ).sortedByDescending { it.length }

    private val positiveCriteria = listOf(
        "only keep ones with", "narrow down to", "narrow it to", "only include", "must include",
        "it must include", "must have", "only keep", "narrow to", "criteria:", "criteria"
    ).sortedByDescending { it.length }

    private val multiContext = listOf(
        "bearing in mind", "keeping in mind", "for context", "with context", "as background"
    ).sortedByDescending { it.length }

    private val fillers = Regex(
        """\b(?:please|now|instead|next|this time|for the next search|command\s+(?:one|two|three|four|five|six|seven|eight|nine|ten|\d+)|number\s+(?:one|two|three|four|five|six|seven|eight|nine|ten|\d+))\b"""
    )

    private val framing = listOf(
        "i want to", "i would like to", "i'd like to", "id like to", "can we", "can you", "could you",
        "let's", "lets", "please", "watson", "the"
    )

    fun parse(raw: String): Route {
        if (isNavigationUtterance(raw)) {
            val quoted = ScoutGate.parseQuotes(raw)
            return Route(null, quoted.plain, quoted.quotes, emptyList(), emptyList(), Dates(), "", "", navigation = true)
        }
        val quoted = ScoutGate.parseQuotes(raw)
        val plain = quoted.plain
        val lower = plain.lowercase().replace("'", " ").replace("'", " ")
        val collection = isCollection(raw)
        val markers = mutableListOf<Marker>()
        findEngine(lower, plain)?.let { markers += it }
        markers += findDates(lower)
        markers += findPhrases(lower, negativeCriteria, "criteria", "exclude")
        markers += findPhrases(lower, positiveCriteria, "criteria", "include")
        markers += findContext(lower, plain, raw)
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
        }.replace(Regex("\\s+"), " ").trim()
        val foundSites = ScoutSites.find(leftover)
        val withoutSites = ScoutSites.strip(leftover, foundSites)
        val sites = if (foundSites.isNotEmpty() && (siteTopicRemains(withoutSites) || quoted.quotes.isNotEmpty())) foundSites else emptyList()
        val core = if (sites.isNotEmpty()) withoutSites else leftover
        val context = contextBits.joinToString(" ").trim()
        return Route(
            engine = engine,
            core = core,
            quotes = quoted.quotes,
            include = include,
            exclude = exclude,
            dates = dates,
            context = context,
            contextKeywords = meaningful(context).joinToString(" "),
            collection = collection,
            sites = sites
        )
    }

    fun isFamilyCommand(raw: String): Boolean = parse(raw).familyPresent()

    fun engineChoice(raw: String): String? = parse(raw).engine

    fun isEngineCommand(raw: String): Boolean = parse(raw).engine != null

    fun isNavigationUtterance(raw: String): Boolean {
        val text = TalkNormal(raw)
        if (openAlexLead(text)) return false
        if (text.startsWith("go to ") || text.startsWith("visit ") || text.startsWith("take me to ") || text.startsWith("go on ")) return true
        if (text.startsWith("open ")) return true
        val command = uk.pixelinteractor.app.talk.TalkCommands.parse(raw)
        return command.kind in setOf(
            uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO,
            uk.pixelinteractor.app.talk.TalkCommands.Kind.BACK,
            uk.pixelinteractor.app.talk.TalkCommands.Kind.FORWARD,
            uk.pixelinteractor.app.talk.TalkCommands.Kind.RELOAD
        )
    }

    fun familyAllowedSpoken(raw: String): Boolean {
        val route = parse(raw)
        if (route.engine != null) return true
        if (!route.familyPresent() && route.sites.isEmpty()) return false
        if (route.sites.isNotEmpty() && !route.familyPresent()) {
            val lower = TalkNormal(raw)
            if (ScoutGate.matchedTrigger(raw) != null) return true
            val first = lower.split(" ").firstOrNull().orEmpty()
            return first in setOf("what", "why", "how", "who", "when", "where", "which", "is", "are", "does", "did", "can", "could", "should", "would")
        }
        if (markerNearStart(raw)) return true
        val lower = TalkNormal(raw)
        if (ScoutGate.matchedTrigger(raw) != null) return true
        val first = lower.split(" ").firstOrNull().orEmpty()
        return first in setOf("what", "why", "how", "who", "when", "where", "which", "is", "are", "does", "did", "can", "could", "should", "would")
    }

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

    fun spokenTopic(core: String, quotes: List<String>): String {
        val quotedUser = quotes.joinToString(" ") { quotedTerm(it) }
        return listOf(core, quotedUser).filter { it.isNotBlank() }.joinToString(" ").trim()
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

    fun topicRemains(raw: String): Boolean {
        var text = raw.lowercase()
        text = fillers.replace(text, " ")
        var changed = true
        while (changed) {
            changed = false
            val trimmed = text.replace(Regex("\\s+"), " ").trim()
            for (lead in framing.sortedByDescending { it.length }) {
                if (trimmed == lead) return false
                if (trimmed.startsWith("$lead ")) {
                    text = trimmed.removePrefix(lead).trim()
                    changed = true
                    break
                }
            }
        }
        text = text.replace(Regex("""\b(?:to find|for|the|a|an)\b"""), " ")
        return meaningful(text).isNotEmpty()
    }

    private fun siteTopicRemains(raw: String): Boolean {
        val skip = setOf("collect", "gather", "curate", "from", "search", "find", "research")
        return meaningful(raw).any { it !in skip }
    }

    private fun isCollection(raw: String): Boolean {
        val trigger = ScoutGate.matchedTrigger(raw) ?: return false
        return trigger.second == "gather"
    }

    private fun markerNearStart(raw: String): Boolean {
        val quoted = ScoutGate.parseQuotes(raw)
        var text = quoted.plain.lowercase().replace(Regex("\\s+"), " ").trim()
        var changed = true
        while (changed) {
            changed = false
            for (lead in framing.sortedByDescending { it.length }) {
                if (text.startsWith("$lead ")) {
                    text = text.removePrefix(lead).trim()
                    changed = true
                    break
                }
            }
        }
        val starts = (negativeCriteria + positiveCriteria + multiContext + listOf("context", "background", "date range", "dated", "published", "from", "between", "since", "before", "after"))
        return starts.any { text.startsWith(it) }
    }

    private fun findEngine(lower: String, plain: String): Marker? {
        findBareEngine(lower)?.let { return it }
        findLeadingEngine(lower)?.let { return it }
        var best: Marker? = null
        for (verb in engineVerbs) {
            var from = 0
            while (true) {
                val at = indexOfWords(lower, verb, from) ?: break
                var afterVerb = skipSpace(lower, at + verb.length)
                if (lower.startsWith("the ", afterVerb)) afterVerb = skipSpace(lower, afterVerb + 3)
                for ((name, engine) in engineNames) {
                    if (nameMatch(lower, name, afterVerb)) {
                        var end = afterVerb + name.length
                        end = consumeEngineTail(lower, end)
                        val marker = Marker(at, end, "engine", "engine", engine)
                        if (best == null || marker.start < best.start) best = marker
                        break
                    }
                }
                from = at + 1
            }
        }
        if (best == null) best = findEngineAnywhere(lower)
        return best
    }

    private fun findEngineAnywhere(lower: String): Marker? {
        val distinctive = engineNames.filter { it.second != "Google" }
        var best: Marker? = null
        for ((name, engine) in distinctive) {
            var from = 0
            while (true) {
                val at = indexOfWords(lower, name, from) ?: break
                val after = lower.substring((at + name.length).coerceAtMost(lower.length)).trimStart()
                val blockedBrave = engine == "Brave" && (after.startsWith("new world") || lower.startsWith("braveheart", at))
                if (!blockedBrave) {
                    val marker = Marker(at, at + name.length, "engine", "engine", engine)
                    if (best == null || marker.start < best.start) best = marker
                    break
                }
                from = at + 1
            }
        }
        return best
    }

    private fun findBareEngine(lower: String): Marker? {
        val stripped = stripFillers(lower)
        for ((name, engine) in engineNames) {
            if (stripped == name || stripped == "$name search engine") {
                val at = lower.indexOf(name).coerceAtLeast(0)
                return Marker(at, (at + name.length).coerceAtMost(lower.length), "engine", "engine", engine)
            }
        }
        return null
    }

    private fun findLeadingEngine(lower: String): Marker? {
        val text = stripLeadingFraming(lower)
        val offset = lower.indexOf(text).coerceAtLeast(0)
        for ((name, engine) in engineNames) {
            if (!nameMatch(text, name, 0)) continue
            var end = name.length
            end = consumeEngineTail(text, end)
            val rest = text.substring(end).trim()
            if (rest.startsWith("for ") || rest.startsWith(",") || text.getOrNull(name.length) == ',') {
                return Marker(offset, offset + end, "engine", "engine", engine)
            }
        }
        return null
    }

    private fun findDates(lower: String): List<Marker> {
        val found = mutableListOf<Marker>()
        val patterns = listOf(
            Regex("""\bfrom\s+(1[0-9]{3}|20[0-9]{2})\s+to\s+(1[0-9]{3}|20[0-9]{2})\b""") to "range",
            Regex("""\bbetween\s+(1[0-9]{3}|20[0-9]{2})\s+and\s+(1[0-9]{3}|20[0-9]{2})\b""") to "range",
            Regex("""\b(?:date range|dated|published)\s+(?:from\s+)?(1[0-9]{3}|20[0-9]{2})(?:\s+to\s+(1[0-9]{3}|20[0-9]{2}))?\b""") to "dated",
            Regex("""\bsince\s+(1[0-9]{3}|20[0-9]{2})\b""") to "since",
            Regex("""\bbefore\s+(1[0-9]{3}|20[0-9]{2})\b""") to "before",
            Regex("""\bafter\s+(1[0-9]{3}|20[0-9]{2})\b""") to "after"
        )
        for ((pattern, kind) in patterns) {
            pattern.findAll(lower).forEach { match ->
                val years = Regex("""(1[0-9]{3}|20[0-9]{2})""").findAll(match.value).map { it.value.toInt() }.toList()
                if (years.isNotEmpty() && years.all { it >= 1990 }) {
                    found += Marker(match.range.first, match.range.last + 1, "criteria", "date", payload = "$kind:${match.value}")
                }
            }
        }
        return found
    }

    private fun findContext(lower: String, plain: String, raw: String): List<Marker> {
        val found = findPhrases(lower, multiContext, "context", "context").toMutableList()
        for (word in listOf("context", "background")) {
            var from = 0
            while (true) {
                val at = indexOfWords(lower, word, from) ?: break
                if (bareContextAllowed(lower, plain, raw, word, at)) {
                    found += Marker(at, at + word.length, "context", "context")
                }
                from = at + 1
            }
        }
        return found
    }

    private fun bareContextAllowed(lower: String, plain: String, raw: String, word: String, at: Int): Boolean {
        val after = plain.substring((at + word.length).coerceAtMost(plain.length))
        if (word == "background" && after.lowercase().trimStart().startsWith("noise")) return false
        if (word == "context" && after.lowercase().contains(Regex("""^\s*of\b"""))) return false
        val before = lower.substring(0, at).trim()
        if (after.trimStart().startsWith(":") || after.trimStart().startsWith(",")) return true
        if (before.isEmpty() && after.trim().isNotEmpty()) return true
        val trigger = ScoutGate.matchedTrigger(raw)
        if (trigger != null) {
            val triggerAt = indexOfWords(lower, trigger.first) ?: -1
            if (triggerAt >= 0 && triggerAt < at && after.trim().isNotEmpty()) return true
        }
        return false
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

    private fun nameMatch(text: String, name: String, at: Int): Boolean {
        if (!text.startsWith(name, at)) return false
        return wordEnd(text, at + name.length) || text.startsWith("'s", at + name.length)
    }

    private fun consumeEngineTail(text: String, from: Int): Int {
        var i = from
        if (text.startsWith("'s", i)) i += 2
        i = skipSpaceKeep(text, i)
        if (text.startsWith("search engine", i) && wordEnd(text, i + "search engine".length)) {
            i += "search engine".length
        }
        return i
    }

    private fun skipSpaceKeep(text: String, from: Int): Int {
        var i = from
        while (i < text.length && text[i].isWhitespace()) i++
        return i
    }

    private fun stripFillers(lower: String): String {
        var text = fillers.replace(lower, " ")
        text = text.replace(Regex("[^a-z0-9' ]"), " ").replace(Regex("\\s+"), " ").trim()
        text = stripLeadingFraming(text)
        return text
    }

    private fun stripLeadingFraming(lower: String): String {
        var text = lower.replace(Regex("\\s+"), " ").trim()
        var changed = true
        while (changed) {
            changed = false
            for (lead in framing.sortedByDescending { it.length }) {
                if (text.startsWith("$lead ")) {
                    text = text.removePrefix(lead).trim()
                    changed = true
                    break
                }
            }
        }
        return text
    }

    private fun openAlexLead(text: String): Boolean {
        return listOf("open alex", "openalex", "open a lex", "openalytics").any { text == it || text.startsWith("$it ") || text.startsWith("open $it") }
            || text.startsWith("open alex") || text.startsWith("open a lex")
    }

    private fun TalkNormal(raw: String): String =
        uk.pixelinteractor.app.talk.TalkCommands.stripLeadIns(raw).lowercase()
            .replace("'", "").replace("'", "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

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
