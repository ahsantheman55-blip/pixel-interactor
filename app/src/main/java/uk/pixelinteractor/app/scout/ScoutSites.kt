package uk.pixelinteractor.app.scout

object ScoutSites {
    data class Site(val name: String, val domain: String)

    private val sites = listOf(
        Site("stanford encyclopedia of philosophy", "plato.stanford.edu"),
        Site("library of congress", "loc.gov"),
        Site("internet archive", "archive.org"),
        Site("project gutenberg", "gutenberg.org"),
        Site("gutenberg", "gutenberg.org"),
        Site("wikipedia", "en.wikipedia.org"),
        Site("wiki", "en.wikipedia.org"),
        Site("librivox", "librivox.org"),
        Site("youtube", "youtube.com"),
        Site("britannica", "britannica.com"),
        Site("bbc", "bbc.co.uk"),
        Site("loc", "loc.gov"),
        Site("jstor", "jstor.org"),
        Site("pubmed", "pubmed.ncbi.nlm.nih.gov"),
        Site("arxiv", "arxiv.org"),
        Site("british library", "bl.uk"),
        Site("national archives", "nationalarchives.gov.uk"),
        Site("rnib", "rnib.org.uk")
    ).sortedByDescending { it.name.length }

    fun find(plain: String): List<Site> {
        val lower = plain.lowercase()
        val found = mutableListOf<Site>()
        val taken = BooleanArray(plain.length)
        for (site in sites) {
            var from = 0
            while (true) {
                val at = indexOfWords(lower, site.name, from) ?: break
                if ((0 until site.name.length).none { taken.getOrElse(at + it) { false } }) {
                    found += site
                    for (i in at until (at + site.name.length).coerceAtMost(taken.size)) taken[i] = true
                }
                from = at + 1
            }
        }
        Regex("""\b([a-z0-9-]+)\s+dot\s+([a-z0-9-]+)(?:\s+dot\s+([a-z0-9-]+))?\b""").findAll(lower).forEach { match ->
            val domain = listOfNotNull(match.groupValues[1], match.groupValues[2], match.groupValues.getOrNull(3)?.ifBlank { null })
                .joinToString(".")
            if (found.none { it.domain == domain }) found += Site(match.value, domain)
        }
        return found.distinctBy { it.domain }.take(2)
    }

    fun strip(plain: String, sites: List<Site>): String {
        var text = plain
        for (site in sites.sortedByDescending { it.name.length }) {
            text = text.replace(Regex("""(?i)\b${Regex.escape(site.name)}\b"""), " ")
        }
        text = text.replace(Regex("""(?i)\b[a-z0-9-]+\s+dot\s+[a-z0-9-]+(?:\s+dot\s+[a-z0-9-]+)?\b"""), " ")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    fun siteQuery(domain: String, topic: String): String = "site:$domain $topic".trim()

    fun interleave(main: List<uk.pixelinteractor.app.talk.ResearchSearch.Hit>, extras: List<uk.pixelinteractor.app.talk.ResearchSearch.Hit>): List<uk.pixelinteractor.app.talk.ResearchSearch.Hit> {
        val out = mutableListOf<uk.pixelinteractor.app.talk.ResearchSearch.Hit>()
        val seen = mutableSetOf<String>()
        val limit = maxOf(main.size, extras.size)
        for (i in 0 until limit) {
            main.getOrNull(i)?.let { if (seen.add(it.url)) out += it }
            extras.getOrNull(i)?.let { if (seen.add(it.url)) out += it }
        }
        return out
    }

    private fun indexOfWords(text: String, phrase: String, from: Int): Int? {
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
