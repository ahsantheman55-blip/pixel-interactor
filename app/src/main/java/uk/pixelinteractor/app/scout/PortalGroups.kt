package uk.pixelinteractor.app.scout

import uk.pixelinteractor.app.research.SourceDirectories
import java.net.URI

object PortalGroups {
    data class Choice(val name: String, val query: String, val google: Boolean, val domains: List<String>)

    private val extraTrust = mutableMapOf<String, MutableSet<String>>()

    private val groups = mapOf(
        "history" to listOf("history", "roman", "war", "empire", "archive"),
        "chess" to listOf("chess", "kasparov"),
        "news" to listOf("news", "headline"),
        "disability" to listOf("blind", "disability", "sight", "talkback", "rnib"),
        "international relations" to listOf("diplomacy", "treaty", "nato", "foreign"),
        "music" to listOf("music", "jazz", "orchestra"),
        "science" to listOf("science", "physics", "battery", "climate"),
        "philosophy" to listOf("philosophy", "metaphysics", "ethics"),
        "sport" to listOf("sport", "football", "cricket", "olympic"),
        "general research" to listOf("research", "paper", "study")
    )

    private val newsOutlets = setOf("bbc.co.uk", "bbc.com", "cnn.com", "theguardian.com", "nytimes.com", "reuters.com")

    fun choose(topic: String, news: Boolean, entertainment: Boolean): Choice {
        val words = topic.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val subject = subjectOf(topic, news, entertainment)
        val short = words.size <= 6
        val domains = domainsFor(subject)
        return if (short && subject != "general research" && domains.isNotEmpty()) {
            val sites = domains.joinToString(" OR ") { "site:$it" }
            Choice(subject, "$topic $sites", google = true, domains)
        } else {
            Choice("Google", topic, google = true, domains)
        }
    }

    fun subjectOf(topic: String, news: Boolean, entertainment: Boolean): String {
        if (news) return "news"
        if (entertainment) return "sport"
        val lower = topic.lowercase()
        return groups.entries.firstOrNull { (_, keys) -> keys.any { lower.contains(it) } }?.key ?: "general research"
    }

    fun domainsFor(subject: String): List<String> {
        val fromDirs = SourceDirectories.all().filter { entry ->
            val hay = "${entry.subject} ${entry.title} ${entry.kind}".lowercase()
            when (subject) {
                "history" -> hay.contains("history") || hay.contains("archive") || hay.contains("library")
                "philosophy" -> hay.contains("philosophy")
                "science" -> hay.contains("science") || hay.contains("arxiv")
                "disability" -> entry.kind == "blind"
                "news" -> hay.contains("bbc")
                "sport" -> hay.contains("bbc")
                "music" -> hay.contains("music") || hay.contains("britannica")
                "chess" -> hostSafe(entry.url)
                "international relations" -> hay.contains("britannica") || hay.contains("wikipedia")
                else -> entry.kind == "academic" || entry.kind == "directory"
            }
        }.mapNotNull { hostOf(it.url) }.distinct()
        val trusted = extraTrust[subject].orEmpty()
        return (fromDirs + trusted).distinct().take(6)
    }

    fun trust(site: String, subject: String) {
        val host = site.lowercase().removePrefix("www.").trim()
        extraTrust.getOrPut(subject.lowercase()) { mutableSetOf() }.add(host)
    }

    fun rank(hits: List<uk.pixelinteractor.app.talk.ResearchSearch.Hit>, topic: String, news: Boolean): List<uk.pixelinteractor.app.talk.ResearchSearch.Hit> {
        val subject = subjectOf(topic, news, entertainment = false)
        val trusted = domainsFor(subject).toSet()
        return hits.sortedByDescending { hit ->
            val host = hostOf(hit.url)
            var score = 0
            if (trusted.any { host == it || host.endsWith(".$it") }) score += 20
            if (!news && newsOutlets.any { host == it || host.endsWith(".$it") }) score -= 8
            score
        }
    }

    fun isSearchEngine(url: String): Boolean {
        val host = hostOf(url)
        return listOf("google.", "mojeek.", "bing.", "brave.", "duckduckgo.", "search.brave").any { host.contains(it) }
    }

    private fun hostSafe(url: String): Boolean {
        val host = hostOf(url)
        return host.contains("wikipedia") || host.contains("britannica") || host.contains("chess")
    }

    fun hostOf(url: String): String = try {
        URI(url).host.orEmpty().lowercase().removePrefix("www.")
    } catch (_: Exception) {
        ""
    }
}
