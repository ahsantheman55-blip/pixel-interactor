package uk.pixelinteractor.app.scout

object ScoutGate {
    data class QuoteParse(val plain: String, val quotes: List<String>, val closed: Boolean)
    data class Query(
        val keywords: String,
        val quotes: List<String>,
        val group: String,
        val googleNow: Boolean,
        val hobby: Boolean,
        val subject: String,
        val contextKeywords: String = ""
    ) {
        fun searchText(): String {
            val quoted = quotes.joinToString(" ") { "\"$it\"" }
            return listOf(keywords, quoted, contextKeywords).filter { it.isNotBlank() }.joinToString(" ").trim()
        }
    }

    private val weak = setOf(
        "test", "list", "source", "index", "question", "challenge", "judge", "rate", "rank",
        "balance", "weigh", "measure", "spot", "chart", "trace", "learn", "study", "review",
        "consider", "scan", "skim", "outline", "overview", "versus", "audit", "grade", "gauge",
        "catalogue", "catalog", "bundle", "inventory", "dossier", "bibliography", "get me",
        "give me", "show me"
    )

    private val framing = listOf(
        "help me", "i want to", "i'd like to", "i would like to", "can you", "could you", "please", "i need to"
    )

    private val hobbies = listOf(
        "cricket", "chess", "football", "sport", "sports", "recipe", "recipes", "cooking", "craft",
        "crafts", "gardening", "travel", "film", "films", "movie", "movies", "tv", "television",
        "music listening", "game", "games", "shopping"
    )

    val triggers: List<Pair<String, String>> = listOf(
        "search" to "search", "search for" to "search", "search about" to "search", "search up" to "search",
        "search out" to "search", "search around" to "search", "search online" to "search",
        "search the internet" to "search", "look for" to "search", "look up" to "search", "lookup" to "search",
        "seek" to "search", "seek out" to "search", "hunt for" to "search", "hunt down" to "search",
        "track down" to "search", "trace" to "search", "trace back" to "search", "locate" to "search",
        "pinpoint" to "search", "unearth" to "search", "uncover" to "search", "dig up" to "search",
        "dig out" to "search", "ferret out" to "search", "root out" to "search", "fish out" to "search",
        "sniff out" to "search", "seek information" to "search", "get information" to "search",
        "get me information" to "search", "bring me" to "search", "fetch me" to "search", "fetch" to "search",
        "retrieve" to "search", "pull up" to "search", "turn up" to "search", "come up with" to "search",
        "show me" to "search", "give me" to "search", "get me" to "search", "find" to "search",
        "find me" to "search", "find out" to "search", "find out about" to "search",
        "find out more about" to "search", "find more about" to "search", "find information" to "search",
        "find sources" to "search", "find material" to "search", "find resources" to "search",
        "find articles" to "search", "discover" to "search", "rediscover" to "search", "identify" to "search",
        "spot" to "search", "light upon" to "search", "chance upon" to "search", "stumble upon" to "search",
        "query" to "search", "make enquiries about" to "search", "enquire about" to "search",
        "inquire about" to "search", "enquire" to "search", "inquire" to "search",
        "research" to "research", "do research" to "research", "do some research" to "research",
        "research into" to "research", "investigate" to "research", "investigate into" to "research",
        "probe" to "research", "probe into" to "research", "explore" to "research", "explore into" to "research",
        "look into" to "research", "take a look at" to "research", "have a look at" to "research",
        "look at" to "research", "look through" to "research", "look over" to "research", "go into" to "research",
        "go over" to "research", "go through" to "research", "dig into" to "research",
        "dig deeper into" to "research", "delve into" to "research", "dive into" to "research",
        "dive deep into" to "research", "deep dive" to "research", "deep dive into" to "research",
        "plunge into" to "research", "get into" to "research", "get to the bottom of" to "research",
        "get inside" to "research", "examine" to "research", "scrutinise" to "research",
        "scrutinize" to "research", "inspect" to "research", "dissect" to "research", "unpack" to "research",
        "break down" to "research", "analyse" to "research", "analyze" to "research", "consider" to "research",
        "contemplate" to "research", "reflect on" to "research", "ponder" to "research",
        "mull over" to "research", "think about" to "research", "think through" to "research",
        "work through" to "research", "weigh" to "research", "study" to "research", "study up on" to "research",
        "do a study" to "research", "research the background" to "research", "learn about" to "research",
        "learn" to "research", "learn more about" to "research", "read up on" to "research",
        "read about" to "research", "read into" to "research", "brush up on" to "research",
        "freshen up on" to "research", "bone up on" to "research", "swot up on" to "research",
        "familiarise myself with" to "research", "familiarize myself with" to "research",
        "get acquainted with" to "research", "get to know" to "research", "understand" to "research",
        "help me understand" to "research", "make sense of" to "research", "get a grip on" to "research",
        "get a handle on" to "research", "grasp" to "research", "fathom" to "research",
        "figure out" to "research", "work out" to "research", "puzzle out" to "research",
        "decode" to "research", "decipher" to "research", "illuminate" to "research",
        "shed light on" to "research", "throw light on" to "research", "clarify" to "research",
        "explain" to "research", "explain to me" to "research", "tell me about" to "research",
        "tell me more about" to "research", "tell me why" to "research", "tell me how" to "research",
        "inform me about" to "research", "fill me in on" to "research", "brief me on" to "research",
        "update me on" to "research", "catch me up on" to "research", "educate me on" to "research",
        "teach me about" to "research", "enlighten me on" to "research", "introduce me to" to "research",
        "give me an overview" to "research", "overview" to "research", "summarise" to "research",
        "summarize" to "research", "outline" to "research", "sketch out" to "research", "map out" to "research",
        "chart" to "research", "lay out" to "research", "set out" to "research", "walk me through" to "research",
        "take me through" to "research", "guide me through" to "research", "browse" to "research",
        "browse around" to "research", "survey" to "research", "scan" to "research", "skim" to "research",
        "peruse" to "research", "comb through" to "research", "trawl" to "research",
        "trawl through" to "research", "sift through" to "research", "rummage through" to "research",
        "scour" to "research", "canvass" to "research", "reconnoitre" to "research", "scout" to "research",
        "scout for" to "research", "scout out" to "research", "follow up on" to "research",
        "pursue" to "research", "look further into" to "research", "follow the trail" to "research",
        "compare" to "compare", "compare and contrast" to "compare", "contrast" to "compare",
        "juxtapose" to "compare", "set against" to "compare", "weigh up" to "compare",
        "weigh against" to "compare", "balance" to "compare", "debate" to "compare",
        "argue both sides" to "compare", "both sides" to "compare", "for and against" to "compare",
        "pros and cons" to "compare", "advantages and disadvantages" to "compare",
        "the case for" to "compare", "the case against" to "compare", "opposing views" to "compare",
        "rival views" to "compare", "differing views" to "compare", "counterargument" to "compare",
        "counter argument" to "compare", "the other side" to "compare", "versus" to "compare",
        "measure against" to "compare", "pit against" to "compare", "see how they differ" to "compare",
        "distinguish" to "compare", "differentiate" to "compare", "correlate" to "compare",
        "evaluate" to "evaluate", "appraise" to "evaluate", "assess" to "evaluate", "rate" to "evaluate",
        "rank" to "evaluate", "grade" to "evaluate", "judge" to "evaluate", "gauge" to "evaluate",
        "measure" to "evaluate", "review" to "evaluate", "critique" to "evaluate", "criticise" to "evaluate",
        "critically examine" to "evaluate", "vet" to "evaluate", "verify" to "evaluate",
        "validate" to "evaluate", "fact check" to "evaluate", "fact-check" to "evaluate",
        "check the facts" to "evaluate", "test the claims" to "evaluate", "test" to "evaluate",
        "audit" to "evaluate", "scrutinise the evidence" to "evaluate", "weigh the evidence" to "evaluate",
        "judge the quality" to "evaluate", "weigh the quality" to "evaluate", "check the quality" to "evaluate",
        "inspect the quality" to "evaluate", "is it credible" to "evaluate", "is it reliable" to "evaluate",
        "how reliable" to "evaluate", "how credible" to "evaluate", "how trustworthy" to "evaluate",
        "how good is" to "evaluate", "is it worth" to "evaluate", "worth reading" to "evaluate",
        "challenge" to "evaluate", "question" to "evaluate", "interrogate" to "evaluate",
        "cross examine" to "evaluate", "cross-examine" to "evaluate", "adjudicate" to "evaluate",
        "arbitrate" to "evaluate",
        "gather" to "gather", "collect" to "gather", "compile" to "gather", "collate" to "gather",
        "assemble" to "gather", "amass" to "gather", "accumulate" to "gather", "curate" to "gather",
        "muster" to "gather", "round up" to "gather", "a roundup of" to "gather", "harvest" to "gather",
        "source" to "gather", "stock up on" to "gather", "bring together" to "gather",
        "pull together" to "gather", "put together" to "gather", "build a list" to "gather",
        "make a list" to "gather", "list" to "gather", "catalogue" to "gather", "catalog" to "gather",
        "index" to "gather", "inventory" to "gather", "anthologise" to "gather", "dossier" to "gather",
        "build a dossier" to "gather", "reading list" to "gather", "bibliography" to "gather",
        "bundle" to "gather", "group together" to "gather"
    ).sortedByDescending { it.first.length }

    fun acceptsSpoken(raw: String, expectedReply: Boolean): Boolean {
        val text = raw.trim()
        if (text.isBlank()) return false
        if (expectedReply && text.split(Regex("\\s+")).any { it.isNotBlank() }) return true
        val lower = normal(text)
        if (ScoutRouter.isEngineCommand(text)) return true
        if (lower.contains("search google") || ScoutEngines.named(text) != null) return true
        if (ScoutRouter.familyAllowedSpoken(text)) return true
        if (hasQuoteMarker(text)) return true
        if (startsWithQuestion(lower)) return true
        return matchedTrigger(text) != null
    }

    fun matchedTrigger(raw: String): Pair<String, String>? {
        val lower = normal(raw)
        for ((phrase, group) in triggers) {
            val at = indexOfWords(lower, phrase) ?: continue
            if (phrase in weak && !weakAllowed(lower, at)) continue
            return phrase to group
        }
        return null
    }

    fun parseQuotes(raw: String): QuoteParse {
        val quotes = mutableListOf<String>()
        val plain = StringBuilder()
        var i = 0
        val text = raw
        var closed = true
        while (i < text.length) {
            val opener = if (i == 0 || !text[i - 1].isLetterOrDigit()) openerAt(text, i) else null
            if (opener != null) {
                var start = i + opener.length
                start = skipOpeningQuote(text, start)
                val closer = closerAt(text, start)
                val end = closer?.first ?: text.length
                val phrase = text.substring(start, end).trim().trim('"', '“', '”', ',', '.', ' ')
                if (phrase.isNotBlank()) quotes += phrase
                closed = closer != null
                i = if (closer != null) closer.first + closer.second else text.length
                continue
            }
            if (text[i] == '"' || text[i] == '“' || text[i] == '”') {
                val mark = text[i]
                val end = text.indexOfAny(charArrayOf('"', '“', '”'), i + 1).let { if (it < 0) text.length else it }
                val phrase = text.substring(i + 1, end).trim()
                if (phrase.isNotBlank()) quotes += phrase
                closed = end < text.length
                i = if (end < text.length) end + 1 else text.length
                continue
            }
            plain.append(text[i])
            i++
        }
        return QuoteParse(plain.toString().replace(Regex("\\s+"), " ").trim(), quotes, closed || quotes.isEmpty())
    }

    fun hasQuoteMarker(raw: String): Boolean {
        val lower = raw.lowercase()
        return openerAt(raw, 0) != null || Regex("""\b(?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|\d+(?:st|nd|rd|th)?)[,.]?\s+(?:quote|quotes|quoted|coat|code|quart)\b""").containsMatchIn(lower) ||
            Regex("""\bquote\s+(?:number\s+)?(?:one|two|three|four|five|six|seven|eight|nine|ten|\d+)\b""").containsMatchIn(lower) ||
            Regex("""\bquote\b.+\b(?:unquote|un quote|end of quote)\b""").containsMatchIn(lower) ||
            raw.contains('"') || raw.contains('“')
    }

    fun endsWithCloser(raw: String): Boolean {
        val lower = raw.lowercase().trim().trimEnd('.', '!', '?', ',', ';', ':')
        return closers.any { lower.endsWith(it) } || raw.trim().trimEnd('.', ',', '!', '?').endsWith('"') || raw.trim().endsWith('”')
    }

    fun hasClosedQuote(raw: String): Boolean {
        val parsed = parseQuotes(raw)
        return parsed.quotes.isNotEmpty() && parsed.closed
    }

    fun buildQuery(raw: String): Query {
        val parsed = parseQuotes(raw)
        val route = ScoutRouter.parse(raw)
        val named = ScoutEngines.named(raw)
        val googleNow = named?.engine == "Google" || normal(raw).contains("search google")
        val trigger = matchedTrigger(parsed.plain.ifBlank { raw })
        var text = if ((route.familyPresent() || route.sites.isNotEmpty()) && !route.navigation) route.core else parsed.plain
        text = stripFraming(text, trigger?.first)
        if (text.lowercase().startsWith("for ")) text = text.substring(4).trim()
        if (!route.familyPresent() || route.navigation) {
            text = text.replace(Regex("(?i)\\bsearch google\\b"), " ")
        }
        contextNote = route.context.ifBlank { contextBits(text).joinToString("; ") }
        val keywords = meaningful(text).distinct().joinToString(" ").trim()
        val quoteSubject = parsed.quotes.joinToString(" ").split(" ").filter { it.length > 2 }.take(2).joinToString(" ")
        val subject = keywords.split(" ").filter { it.length > 2 }.take(2).joinToString(" ").ifBlank { quoteSubject }
        val hobby = hobbies.any { wholeWord(normal(raw), it) || wholeWord(keywords, it) }
        val onlyQuotes = keywords.isBlank() && parsed.quotes.isNotEmpty()
        return Query(
            if (onlyQuotes) "" else keywords,
            parsed.quotes,
            trigger?.second ?: "search",
            googleNow,
            hobby,
            subject,
            route.contextKeywords
        )
    }

    var contextNote: String = ""
        private set

    fun rememberContext(note: String) {
        contextNote = note
    }

    fun relatedFields(query: String): List<String> {
        val lower = query.lowercase()
        val hits = associations.filter { (area, _) -> wholeWord(lower, area) }.flatMap { it.second }
        return hits.distinct().take(3)
    }

    private fun wholeWord(text: String, phrase: String): Boolean {
        return Regex("""(?:^|[^a-z0-9])${Regex.escape(phrase)}(?:[^a-z0-9]|$)""").containsMatchIn(text.lowercase())
    }

    private fun weakAllowed(lower: String, at: Int): Boolean {
        if (at == 0) return true
        val before = lower.substring(0, at).trim()
        return framing.any { before == it || before.endsWith(" $it") }
    }

    private fun stripFraming(text: String, trigger: String?): String {
        var out = text
        val leads = framing + listOf("i want to do research about", "i'd like to research", "do some research on", "find out about", "i want to know about", "what is", "what are", "tell me", "can you")
        var changed = true
        while (changed) {
            changed = false
            val lower = out.lowercase()
            for (lead in leads.sortedByDescending { it.length }) {
                if (lower.startsWith("$lead ")) {
                    out = out.substring(lead.length).trim()
                    changed = true
                    break
                }
            }
        }
        if (trigger != null) {
            val lower = out.lowercase()
            if (lower.startsWith("$trigger ")) out = out.substring(trigger.length).trim()
        }
        return out.replace(Regex("(?i)\\b(?:um|er|well|you know)\\b"), " ").replace(Regex("\\s+"), " ").trim()
    }

    private fun meaningful(text: String): List<String> {
        val stop = setOf("a", "an", "the", "of", "to", "for", "and", "or", "in", "on", "about", "please")
        return text.lowercase().replace(Regex("[^a-z0-9' ]"), " ").split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in stop }
    }

    private fun contextBits(text: String): List<String> {
        val bits = mutableListOf<String>()
        Regex("""\b(?:1[0-9]{3}|20[0-9]{2}|[0-9]{1,2}(?:st|nd|rd|th)? century)\b""", RegexOption.IGNORE_CASE)
            .findAll(text).forEach { bits += it.value.lowercase() }
        Regex("""\b(?:before|after|during|since|in|about|for|with)\s+[A-Za-z0-9][A-Za-z0-9 ]{1,40}""", RegexOption.IGNORE_CASE)
            .findAll(text).forEach { bits += it.value.lowercase() }
        listOf("primary sources", "timeline", "biography", "definition", "history", "evidence").forEach {
            if (text.lowercase().contains(it)) bits += it
        }
        return bits
    }

    private fun startsWithQuestion(lower: String): Boolean {
        val first = lower.split(" ").firstOrNull().orEmpty()
        return first in setOf("what", "why", "how", "who", "when", "where", "which", "is", "are", "does", "did", "can", "could", "should", "would")
    }

    private fun normal(raw: String): String =
        raw.lowercase().replace("'", "").replace("’", "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun indexOfWords(text: String, phrase: String): Int? {
        val pattern = Regex("""(?:^|\s)${Regex.escape(phrase)}(?:\s|$)""")
        val match = pattern.find(text) ?: return null
        return if (match.value.startsWith(" ")) match.range.first + 1 else match.range.first
    }

    private val ordinals = mapOf(
        "first" to 1, "1st" to 1, "second" to 2, "2nd" to 2, "third" to 3, "3rd" to 3,
        "fourth" to 4, "4th" to 4, "fifth" to 5, "5th" to 5, "sixth" to 6, "6th" to 6,
        "seventh" to 7, "7th" to 7, "eighth" to 8, "8th" to 8, "ninth" to 9, "9th" to 9,
        "tenth" to 10, "10th" to 10
    )
    private val numberWords = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10
    )
    private val closers = listOf(
        "end of quotation", "end of quote", "close quotes", "close quote", "end quotes", "end quote",
        "unquotes", "unquoted", "un quote", "un-quote", "unquote", "un coat", "uncoat",
        "on quote", "and quote", "quote off", "quotes off", "end phrase"
    )

    private fun openerAt(text: String, from: Int): String? {
        val slice = text.substring(from)
        val lower = slice.lowercase()
        val numbered = Regex("""^(?:(?:the\s+)?)(?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|\d+(?:st|nd|rd|th)?)[,.]?\s+(?:quote|quotes|quoted|coat|code|quart)\b""").find(lower)
        if (numbered != null) return slice.substring(0, numbered.range.last + 1)
        val quoteN = Regex("""^quote\s+(?:number\s+)?(?:one|two|three|four|five|six|seven|eight|nine|ten|\d+)\b""").find(lower)
        if (quoteN != null) return slice.substring(0, quoteN.range.last + 1)
        val exact = Regex("""^exact phrase\b""").find(lower)
        if (exact != null) return slice.substring(0, exact.range.last + 1)
        if (Regex("""^quote\b""").containsMatchIn(lower) && closerAt(text, from + 5) != null) return slice.substring(0, 5)
        if (Regex("""^(?:quotes|quoted)\b""").containsMatchIn(lower) && closerAt(text, from) != null) {
            val word = Regex("""^(?:quotes|quoted)\b""").find(lower)!!.value
            return slice.substring(0, word.length)
        }
        return null
    }

    private fun skipOpeningQuote(text: String, from: Int): Int {
        var i = from
        fun skipNoise() {
            while (i < text.length && (text[i].isWhitespace() || text[i] == ',' || text[i] == '.' || text[i] == ':' || text[i] == ';')) i++
        }
        skipNoise()
        val rest = text.substring(i)
        val lower = rest.lowercase()
        if (lower.startsWith("quote ") || lower.startsWith("quote,") || lower == "quote") {
            i += 5
            skipNoise()
        }
        while (i < text.length && (text[i] == '"' || text[i] == '“' || text[i] == '”')) i++
        skipNoise()
        return i
    }

    private fun closerAt(text: String, from: Int): Pair<Int, Int>? {
        val lower = text.lowercase()
        var best: Pair<Int, Int>? = null
        for (closer in closers) {
            val at = lower.indexOf(closer, from)
            if (at >= 0 && (best == null || at < best.first)) best = at to closer.length
        }
        val quoteAt = text.indexOfAny(charArrayOf('"', '“', '”'), from)
        if (quoteAt >= 0 && (best == null || quoteAt < best.first)) best = quoteAt to 1
        return best
    }

    private val associations = listOf(
        "war" to listOf("military history", "peace studies", "ethics"),
        "warfare" to listOf("military history", "peace studies", "political science"),
        "literature" to listOf("literary criticism", "social history"),
        "law" to listOf("legal history", "jurisprudence", "political science"),
        "roman law" to listOf("legal history", "classics"),
        "metaphysics" to listOf("philosophy", "epistemology"),
        "battery" to listOf("electrochemistry", "materials science", "energy storage"),
        "jazz" to listOf("music history", "cultural history"),
        "medicine" to listOf("public health", "history of medicine"),
        "climate" to listOf("environmental science", "policy"),
        "education" to listOf("pedagogy", "social history"),
        "economics" to listOf("economic history", "political economy"),
        "religion" to listOf("theology", "history of religion"),
        "art" to listOf("art history", "aesthetics"),
        "music" to listOf("musicology", "cultural history"),
        "film" to listOf("film studies", "cultural history"),
        "psychology" to listOf("cognitive science", "history of psychology"),
        "biology" to listOf("ecology", "history of science"),
        "physics" to listOf("history of science", "philosophy of science"),
        "chemistry" to listOf("materials science", "history of science"),
        "computing" to listOf("history of computing", "software engineering"),
        "language" to listOf("linguistics", "philology"),
        "empire" to listOf("imperial history", "postcolonial studies"),
        "trade" to listOf("economic history", "maritime history"),
        "migration" to listOf("social history", "demography"),
        "border" to listOf("political geography", "international relations"),
        "ethics" to listOf("moral philosophy", "applied ethics"),
        "politics" to listOf("political science", "political history"),
        "architecture" to listOf("architectural history", "urban studies"),
        "agriculture" to listOf("rural history", "environmental history"),
        "energy" to listOf("energy policy", "environmental science"),
        "health" to listOf("public health", "medical sociology"),
        "gender" to listOf("gender studies", "social history"),
        "colonial" to listOf("colonial history", "postcolonial studies"),
        "revolution" to listOf("political history", "social history"),
        "philosophy" to listOf("history of philosophy", "ethics"),
        "mathematics" to listOf("history of mathematics", "logic"),
        "astronomy" to listOf("history of science", "astrophysics"),
        "geology" to listOf("earth science", "environmental history"),
        "anthropology" to listOf("ethnography", "social history"),
        "archaeology" to listOf("ancient history", "material culture")
    )
}
