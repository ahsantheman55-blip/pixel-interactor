package uk.pixelinteractor.app.scout

import org.json.JSONObject
import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.research.CurationEngine
import uk.pixelinteractor.app.research.RuleBook
import uk.pixelinteractor.app.research.WebSearch
import uk.pixelinteractor.app.talk.ResearchSearch
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object ScoutSearch {
    data class Report(
        val hits: List<ResearchSearch.Hit>,
        val query: String,
        val engine: String,
        val tried: List<String>
    )

    fun run(raw: String, filters: CurationEngine.Filters, apiKey: String, rules: RuleBook): Report {
        val built = ScoutGate.buildQuery(filters.query.ifBlank { raw })
        var query = built.searchText().ifBlank { raw }
        if (built.group == "evaluate") query = evaluateQuery(query)
        val tried = mutableListOf<String>()
        if (built.group == "compare") {
            tried += "OpenAlex"
            val (favour, against) = compareQueries(query)
            val hits = interleave(openAlex(favour, apiKey), openAlex(against, apiKey))
            if (hits.size >= 2) {
                val curated = ResearchSearch.curateHits(hits, filters, rules, webOnly = false).first
                if (curated.isNotEmpty()) return Report(curated, query, "OpenAlex", tried)
            }
        } else if (!built.googleNow && !built.hobby) {
            tried += "OpenAlex"
            val main = openAlex(query, apiKey)
            val related = ScoutGate.relatedFields(query).flatMap { openAlex("$query $it", apiKey).take(2) }
            val combined = interleave(main, related)
            if (main.size >= 2 && relatedEnough(main, built.keywords)) {
                val curated = ResearchSearch.curateHits(combined, filters, rules, webOnly = false).first
                if (curated.isNotEmpty()) return Report(curated, query, "OpenAlex", tried)
            }
        }
        tried += "web"
        val webQuery = listOf(query, "best free ${built.subject} materials").filter { it.isNotBlank() }.joinToString(" ")
        val web = WebSearch.search(webQuery).map { ResearchSearch.Hit(it.title, it.url, it.snippet, "web") }
        return Report(web, webQuery, "web", tried)
    }

    fun openAlex(query: String, apiKey: String): List<ResearchSearch.Hit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val key = if (apiKey.isBlank()) "" else "&api_key=${URLEncoder.encode(apiKey, StandardCharsets.UTF_8)}"
        val raw = PageFetch.get("https://api.openalex.org/works?search=$encoded&per-page=8$key", timeoutMs = 8000)
        if (!raw.ok || raw.text.isBlank()) return emptyList()
        return try {
            val results = JSONObject(raw.text).optJSONArray("results") ?: return emptyList()
            (0 until results.length()).mapNotNull { index ->
                val item = results.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("display_name").ifBlank { item.optString("title") }
                val oa = item.optJSONObject("open_access")
                val loc = item.optJSONObject("primary_location")
                val url = oa?.optString("oa_url").orEmpty()
                    .ifBlank { loc?.optString("landing_page_url").orEmpty() }
                    .ifBlank { item.optString("doi") }
                    .ifBlank { item.optString("id") }
                if (title.isBlank() || url.isBlank()) null
                else ResearchSearch.Hit(title, url, item.optJSONArray("topics")?.optJSONObject(0)?.optString("display_name").orEmpty(), "OpenAlex")
            }.sortedByDescending { hit -> if (hit.url.contains("doi.org") || hit.snippet.isNotBlank()) 1 else 0 }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun braveUrl(query: String): String =
        "https://search.brave.com/search?q=${URLEncoder.encode(query, StandardCharsets.UTF_8)}"

    fun mojeekUrl(query: String): String =
        "https://www.mojeek.com/search?q=${URLEncoder.encode(query, StandardCharsets.UTF_8)}"

    fun relatedEnough(hits: List<ResearchSearch.Hit>, keywords: String): Boolean {
        val keys = keywords.lowercase().split(Regex("\\s+")).filter { it.length >= 4 }
        if (keys.isEmpty() || hits.isEmpty()) return hits.isNotEmpty()
        val matched = hits.count { hit ->
            val hay = "${hit.title} ${hit.snippet} ${hit.url}".lowercase()
            keys.any { hay.contains(it) }
        }
        return matched * 2 >= hits.size
    }

    fun compareQueries(query: String): Pair<String, String> = "$query in favour" to "$query against"

    fun evaluateQuery(query: String): String = "$query evidence review"

    private fun interleave(main: List<ResearchSearch.Hit>, related: List<ResearchSearch.Hit>): List<ResearchSearch.Hit> {
        val out = mutableListOf<ResearchSearch.Hit>()
        out += main.take(3)
        out += related.take(2)
        out += main.drop(3)
        return out.distinctBy { it.url }
    }
}
