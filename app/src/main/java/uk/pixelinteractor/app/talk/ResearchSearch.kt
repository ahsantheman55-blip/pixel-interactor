package uk.pixelinteractor.app.talk

import org.json.JSONObject
import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.research.CurationEngine
import uk.pixelinteractor.app.research.RuleBook
import uk.pixelinteractor.app.research.WebSearch
import uk.pixelinteractor.app.research.WikipediaReader
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object ResearchSearch {
    data class Hit(val title: String, val url: String, val snippet: String, val source: String)

    fun search(query: String, filters: CurationEngine.Filters, rules: RuleBook): Pair<List<Hit>, String> {
        val wiki = WikipediaReader.searchCandidates(query).map {
            Hit(it.title, it.url, it.snippet, "Wikipedia")
        }
        val web = WebSearch.search(query).map { Hit(it.title, it.url, it.snippet, "web") }
        val cross = crossref(query)
        val pool = (wiki + web + cross).map {
            CurationEngine.Item(it.title, it.snippet, it.url, source = it.source)
        }
        val curated = CurationEngine.apply(pool, filters, rules, keep = 5)
        val hits = curated.items.map { item ->
            Hit(item.title, item.url, item.snippet, item.source)
        }
        val report = if (filters.mustInclude.isNotEmpty() || filters.mustExclude.isNotEmpty()) curated.report else ""
        return hits to report
    }

    fun webEmpty(query: String): Boolean = WebSearch.search(query).isEmpty()

    fun serpUrl(query: String): String {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        return "https://html.duckduckgo.com/html/?q=$encoded"
    }

    fun googleUrl(query: String): String {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        return "https://www.google.com/search?q=$encoded"
    }

    private fun crossref(query: String): List<Hit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val raw = PageFetch.get("https://api.crossref.org/works?query=$encoded&rows=5")
        if (!raw.ok || raw.text.isBlank()) return emptyList()
        return try {
            val items = JSONObject(raw.text).optJSONObject("message")?.optJSONArray("items") ?: return emptyList()
            (0 until items.length()).mapNotNull { index ->
                val item = items.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optJSONArray("title")?.optString(0).orEmpty()
                val url = item.optString("URL")
                if (title.isBlank() || url.isBlank()) null
                else Hit(title, url, item.optString("abstract").replace(Regex("<[^>]+>"), " ").take(180), "Crossref")
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
