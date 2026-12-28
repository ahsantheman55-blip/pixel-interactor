package uk.pixelinteractor.app.research

object NamedSites {
    data class Site(val name: String, val url: String)

    private val sites = listOf(
        Site("wikipedia", "https://en.wikipedia.org/wiki/Main_Page"),
        Site("wiki", "https://en.wikipedia.org/wiki/Main_Page"),
        Site("project gutenberg", "https://www.gutenberg.org/"),
        Site("gutenberg", "https://www.gutenberg.org/"),
        Site("jstor", "https://www.jstor.org/"),
        Site("google scholar", "https://scholar.google.com/"),
        Site("scholar", "https://scholar.google.com/"),
        Site("bbc", "https://www.bbc.co.uk/"),
        Site("rnib", "https://www.rnib.org.uk/"),
        Site("britannica", "https://www.britannica.com/"),
        Site("internet archive", "https://archive.org/"),
        Site("youtube", "https://www.youtube.com/"),
        Site("pubmed", "https://pubmed.ncbi.nlm.nih.gov/"),
        Site("arxiv", "https://arxiv.org/"),
        Site("british library", "https://www.bl.uk/"),
        Site("national archives", "https://www.nationalarchives.gov.uk/")
    )

    fun match(raw: String): Site? {
        val text = raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val prefixes = listOf("go on ", "go to ", "open ", "visit ", "take me to ", "take me on ")
        val rest = prefixes.firstOrNull { text.startsWith(it) }?.let { text.removePrefix(it).trim() } ?: return null
        if (rest.isBlank() || rest == "sleep" || rest.startsWith("home page")) return null
        return sites.firstOrNull { rest == it.name || rest.startsWith("${it.name} ") }
    }
}
