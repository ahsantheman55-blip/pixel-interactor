package uk.pixelinteractor.app.scout

import java.io.File
import java.net.URI

object PortalGroups {
    data class Choice(val name: String, val domains: List<String>, val restricted: Boolean)

    private val extraTrust = mutableMapOf<String, MutableSet<String>>()
    private var store: File? = null
    private val boosted = mutableSetOf<String>()

    private val domains = mapOf(
        "history" to listOf("worldhistory.org", "nationalarchives.gov.uk", "bl.uk", "europeana.eu", "sourcebooks.fordham.edu"),
        "chess" to listOf("lichess.org", "chess.com", "chessgames.com", "fide.com"),
        "news" to listOf("bbc.co.uk", "reuters.com", "theguardian.com", "apnews.com"),
        "disability" to listOf("rnib.org.uk", "afb.org", "abilitynet.org.uk", "scope.org.uk", "webaim.org"),
        "international relations" to listOf("chathamhouse.org", "cfr.org", "news.un.org"),
        "music" to listOf("archive.org", "discogs.com", "allmusic.com"),
        "science" to listOf("nature.com", "nasa.gov", "science.org", "arxiv.org"),
        "philosophy" to listOf("plato.stanford.edu", "iep.utm.edu"),
        "sport" to listOf("bbc.co.uk", "parasport.org.uk", "paralympic.org", "olympics.com")
    )

    private val words = mapOf(
        "history" to listOf("history", "roman", "war", "empire", "archive"),
        "chess" to listOf("chess", "kasparov"),
        "news" to listOf("news", "headline"),
        "disability" to listOf("blind", "disability", "sight", "talkback", "rnib"),
        "international relations" to listOf("diplomacy", "treaty", "nato", "foreign"),
        "music" to listOf("music", "jazz", "orchestra"),
        "science" to listOf("science", "physics", "battery", "climate"),
        "philosophy" to listOf("philosophy", "metaphysics", "ethics"),
        "sport" to listOf("sport", "football", "cricket", "olympic", "paralympic")
    )

    private val newsOutlets = setOf("bbc.co.uk", "bbc.com", "cnn.com", "theguardian.com", "nytimes.com", "reuters.com", "apnews.com")

    fun attach(file: File) {
        store = file
        if (!file.exists()) return
        file.readLines().forEach { line ->
            val parts = line.split('\t')
            if (parts.size == 2) extraTrust.getOrPut(parts[0]) { mutableSetOf() }.add(parts[1])
        }
    }

    fun choose(topic: String, news: Boolean, entertainment: Boolean): Choice {
        val subject = subjectOf(topic, news, entertainment)
        val list = domainsFor(subject)
        val short = topic.split(Regex("\\s+")).filter { it.isNotBlank() }.size <= 6
        val restricted = short && subject != "general research" && list.isNotEmpty() && !news
        return Choice(subject, list, restricted)
    }

    fun siteFilter(domains: List<String>): String {
        if (domains.isEmpty()) return ""
        return domains.joinToString(" OR ") { domain ->
            if (domain.contains("/")) "site:$domain" else "site:$domain"
        }
    }

    fun subjectOf(topic: String, news: Boolean, entertainment: Boolean): String {
        if (news) return "news"
        val lower = topic.lowercase()
        val sport = words.getValue("sport").any { whole(lower, it) }
        if (entertainment) return if (sport) "sport" else "general research"
        return words.entries.firstOrNull { (_, keys) -> keys.any { whole(lower, it) } }?.key ?: "general research"
    }

    fun domainsFor(subject: String): List<String> {
        val base = domains[subject].orEmpty()
        val trusted = extraTrust[subject].orEmpty()
        return (base + trusted + boosted).distinct().take(8)
    }

    fun trust(site: String, subject: String) {
        val host = site.lowercase().removePrefix("www.").trim()
        extraTrust.getOrPut(subject.lowercase()) { mutableSetOf() }.add(host)
        store?.writeText(extraTrust.flatMap { (subj, hosts) -> hosts.map { "$subj\t$it" } }.joinToString("\n"))
    }

    fun boostFromText(text: String) {
        Regex("""https?://([^/\s]+)""").findAll(text.lowercase()).forEach { match ->
            val host = match.groupValues[1].removePrefix("www.")
            if (host.isNotBlank() && !isSearchEngine("https://$host")) boosted += host
        }
        while (boosted.size > 8) boosted.remove(boosted.first())
    }

    fun rank(hits: List<uk.pixelinteractor.app.talk.ResearchSearch.Hit>, topic: String, news: Boolean): List<uk.pixelinteractor.app.talk.ResearchSearch.Hit> {
        val subject = subjectOf(topic, news, entertainment = false)
        val trusted = domainsFor(subject).map { it.substringBefore("/") }.toSet()
        return hits.sortedByDescending { hit ->
            val host = hostOf(hit.url)
            var score = 0
            if (trusted.any { host == it || host.endsWith(".$it") }) score += 20
            if (boosted.any { host == it || host.endsWith(".$it") }) score += 6
            if (!news && newsOutlets.any { host == it || host.endsWith(".$it") }) score -= 8
            score
        }
    }

    fun isSearchEngine(url: String): Boolean {
        val host = hostOf(url)
        return listOf("google.", "mojeek.", "bing.", "brave.", "duckduckgo.", "search.brave").any { host.contains(it) }
    }

    fun hostOf(url: String): String = try {
        URI(url).host.orEmpty().lowercase().removePrefix("www.")
    } catch (_: Exception) {
        ""
    }

    private fun whole(text: String, word: String): Boolean {
        return Regex("""(?:^|[^a-z0-9])${Regex.escape(word)}(?:[^a-z0-9]|$)""").containsMatchIn(text)
    }
}
