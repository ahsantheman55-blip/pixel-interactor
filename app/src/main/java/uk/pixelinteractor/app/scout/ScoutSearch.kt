package uk.pixelinteractor.app.scout

import org.json.JSONObject
import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.research.CurationEngine
import uk.pixelinteractor.app.research.RuleBook
import uk.pixelinteractor.app.research.WebSearch
import uk.pixelinteractor.app.talk.ResearchSearch
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object ScoutSearch {
    data class Report(
        val hits: List<ResearchSearch.Hit>,
        val query: String,
        val engine: String,
        val tried: List<String>,
        val needsWebPage: Boolean = false
    )

    fun run(raw: String, filters: CurationEngine.Filters, apiKey: String, rules: RuleBook, lastQuery: String = ""): Report {
        val built = ScoutGate.buildQuery(filters.query.ifBlank { raw })
        var query = built.searchText().ifBlank { raw }
        if (built.googleNow && built.keywords.isBlank() && built.quotes.isEmpty() && lastQuery.isNotBlank()) {
            query = lastQuery
        }
        if (built.group == "evaluate") query = evaluateQuery(query)
        val tried = mutableListOf<String>()
        val useOpenAlex = !built.googleNow && !built.hobby
        if (built.group == "compare" && useOpenAlex) {
            tried += "OpenAlex"
            val (favour, against) = compareQueries(query)
            val hits = interleave(openAlex(favour, apiKey), openAlex(against, apiKey))
            val kept = filterScout(hits, filters, rules)
            if (kept.size >= 2) return Report(kept, query, "OpenAlex", tried)
        } else if (useOpenAlex) {
            tried += "OpenAlex"
            val pool = Executors.newFixedThreadPool(2)
            try {
                val mainF = pool.submit<List<ResearchSearch.Hit>> { openAlex(query, apiKey) }
                val main = await(mainF)
                val related = if (main.isEmpty()) emptyList() else {
                    val jobs = ScoutGate.relatedFields(query).take(3).map { field ->
                        pool.submit<List<ResearchSearch.Hit>> { openAlex("$query $field", apiKey).take(2) }
                    }
                    jobs.flatMap { await(it) }
                }
                val combined = interleave(main, related)
                if (main.size >= 2 && relatedEnough(main, built.keywords)) {
                    val kept = filterScout(combined, filters, rules)
                    if (kept.isNotEmpty()) return Report(kept, query, "OpenAlex", tried)
                }
            } finally {
                pool.shutdownNow()
            }
        }
        val webQuery = webQuery(query, built.subject)
        return Report(emptyList(), webQuery, "web", tried + "web pages", needsWebPage = true)
    }

    fun webFallback(query: String, filters: CurationEngine.Filters, rules: RuleBook): List<ResearchSearch.Hit> {
        val web = WebSearch.search(query).map {
            ResearchSearch.Hit(it.title, it.url, it.snippet, hostOf(it.url).ifBlank { "web" })
        }
        return filterScout(web, filters, rules)
    }

    fun filterScout(hits: List<ResearchSearch.Hit>, filters: CurationEngine.Filters, rules: RuleBook): List<ResearchSearch.Hit> {
        val pool = hits.map { CurationEngine.Item(it.title, it.snippet, it.url, source = it.source) }
        val curated = CurationEngine.apply(pool, filters, rules, keep = pool.size.coerceAtLeast(1))
        return curated.items.map { item -> ResearchSearch.Hit(item.title, item.url, item.snippet, item.source) }.take(15)
    }

    fun parseOpenAlex(json: String): List<ResearchSearch.Hit> {
        return try {
            val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
            (0 until results.length()).mapNotNull { index ->
                val item = results.optJSONObject(index) ?: return@mapNotNull null
                val title = text(item, "display_name").ifBlank { text(item, "title") }
                val oa = item.optJSONObject("open_access")
                val loc = item.optJSONObject("primary_location")
                val sourceLoc = loc?.optJSONObject("source")
                val journal = sourceLoc?.let { text(it, "display_name") }.orEmpty()
                val url = text(oa, "oa_url")
                    .ifBlank { text(loc, "landing_page_url") }
                    .ifBlank { text(item, "doi") }
                    .ifBlank { text(item, "id") }
                val open = oa?.optBoolean("is_oa") == true
                if (title.isBlank() || url.isBlank()) null
                else ResearchSearch.Hit(title, url, journal.ifBlank { text(item.optJSONArray("topics")?.optJSONObject(0), "display_name") }, if (journal.isNotBlank()) journal else "OpenAlex") to open
            }.sortedByDescending { it.second }.map { it.first }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun openAlex(query: String, apiKey: String): List<ResearchSearch.Hit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val key = if (apiKey.isBlank()) "" else "&api_key=${URLEncoder.encode(apiKey, StandardCharsets.UTF_8)}"
        val raw = PageFetch.get("https://api.openalex.org/works?search=$encoded&per-page=8$key", timeoutMs = 8000)
        if (!raw.ok || raw.text.isBlank()) return emptyList()
        return parseOpenAlex(raw.text)
    }

    fun braveUrl(query: String): String =
        "https://search.brave.com/search?q=${URLEncoder.encode(query, StandardCharsets.UTF_8)}"

    fun mojeekUrl(query: String): String =
        "https://www.mojeek.com/search?q=${URLEncoder.encode(query, StandardCharsets.UTF_8)}"

    fun relatedEnough(hits: List<ResearchSearch.Hit>, keywords: String): Boolean {
        val ignore = setOf("best", "free", "materials")
        val keys = keywords.lowercase().split(Regex("\\s+")).filter { it.length >= 4 && it !in ignore }
        if (keys.isEmpty() || hits.isEmpty()) return hits.isNotEmpty()
        val matched = hits.count { hit ->
            val hay = "${hit.title} ${hit.snippet} ${hit.url}".lowercase()
            keys.any { hay.contains(it) }
        }
        return matched * 2 >= hits.size
    }

    fun relevanceQuery(query: String): String {
        return query.replace(Regex("(?i)\\bbest free\\b.*?\\bmaterials\\b"), " ").replace(Regex("\\s+"), " ").trim()
    }

    fun compareQueries(query: String): Pair<String, String> = "$query in favour" to "$query against"

    fun evaluateQuery(query: String): String = "$query evidence review"

    fun webQuery(query: String, subject: String): String =
        listOf(query, "best free $subject materials").filter { it.isNotBlank() }.joinToString(" ")

    fun hostOf(url: String): String = try {
        URI(url).host.orEmpty().lowercase().removePrefix("www.")
    } catch (_: Exception) {
        ""
    }

    private fun text(obj: JSONObject?, key: String): String {
        if (obj == null || obj.isNull(key)) return ""
        val value = obj.optString(key).trim()
        return if (value.equals("null", true)) "" else value
    }

    private fun await(future: java.util.concurrent.Future<List<ResearchSearch.Hit>>): List<ResearchSearch.Hit> {
        return try {
            future.get(10, TimeUnit.SECONDS)
        } catch (_: Exception) {
            future.cancel(true)
            emptyList()
        }
    }

    private fun interleave(main: List<ResearchSearch.Hit>, related: List<ResearchSearch.Hit>): List<ResearchSearch.Hit> {
        val out = mutableListOf<ResearchSearch.Hit>()
        out += main.take(3)
        out += related.take(2)
        out += main.drop(3)
        return out.distinctBy { it.url }
    }
}
