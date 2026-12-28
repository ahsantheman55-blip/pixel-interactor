package uk.pixelinteractor.app.research

object AiShortlist {
    data class Site(val name: String, val url: String, val aliases: List<String>)

    val defaults = listOf(
        Site("ChatGPT", "https://chatgpt.com", listOf("chatgpt", "chat gpt", "openai")),
        Site("Claude", "https://claude.ai", listOf("claude", "anthropic")),
        Site("Grok", "https://grok.com", listOf("grok", "xai")),
        Site("Perplexity", "https://www.perplexity.ai", listOf("perplexity")),
        Site("Gemini", "https://gemini.google.com", listOf("gemini", "bard"))
    )

    fun find(name: String): Site? {
        val needle = name.lowercase().trim()
        return defaults.firstOrNull { site ->
            site.name.equals(needle, true) || site.aliases.any { needle.contains(it) }
        }
    }

    fun customise(current: List<Site>, command: String): List<Site> {
        val text = command.lowercase()
        if (text.startsWith("skip ") || text.contains("skip ")) {
            val site = find(text.substringAfter("skip ").trim()) ?: return current
            val next = current.filterNot { it.name == site.name }
            return if (next.size >= 3) next else current
        }
        val named = defaults.filter { site -> site.aliases.any { text.contains(it) } || text.contains(site.name.lowercase()) }
        if (named.size in 3..5) return named
        if (text.contains("use 3") || text.contains("three")) return defaults.take(3)
        if (text.contains("use 4") || text.contains("four")) return defaults.take(4)
        if (text.contains("use 5") || text.contains("five") || text.contains("all")) return defaults
        return current.ifEmpty { defaults }
    }

    fun spoken(sites: List<Site>): String {
        return "AI shortlist, ${sites.size} sites: ${sites.joinToString(", ") { it.name }}."
    }
}
