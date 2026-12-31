package uk.pixelinteractor.app.talk

import org.json.JSONObject
import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.research.CurationEngine
import uk.pixelinteractor.app.research.RuleBook
import uk.pixelinteractor.app.research.WebSearch
import uk.pixelinteractor.app.research.WikipediaReader
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object ResearchSearch {
    data class Hit(val title: String, val url: String, val snippet: String, val source: String)

    fun search(query: String, filters: CurationEngine.Filters, rules: RuleBook, webOnly: Boolean = false): Pair<List<Hit>, String> {
        val engineQuery = engineQuery(query, filters)
        val pool = Executors.newFixedThreadPool(3)
        return try {
            val webF = pool.submit<List<Hit>> {
                WebSearch.search(engineQuery).map { Hit(it.title, decodeUrl(it.url), it.snippet, "web") }
            }
            val wikiF = if (webOnly) null else pool.submit<List<Hit>> {
                WikipediaReader.searchCandidates(engineQuery).map { Hit(it.title, it.url, it.snippet, "Wikipedia") }
            }
            val crossF = if (webOnly) null else pool.submit<List<Hit>> { crossref(engineQuery) }
            val web = await(webF)
            if (webOnly) return curate(web, filters, rules, interleaveSources = false)
            val wiki = wikiF?.let { await(it) }.orEmpty()
            val cross = crossF?.let { await(it) }.orEmpty()
            curate(web + wiki + cross, filters, rules, interleaveSources = true)
        } finally {
            pool.shutdownNow()
        }
    }

    fun engineQuery(query: String, filters: CurationEngine.Filters): String {
        val extra = filters.mustInclude.filter { term -> !query.contains(term, ignoreCase = true) }
        return (listOf(query) + extra).joinToString(" ").trim()
    }

    fun googleUrl(query: String): String =
        "https://www.google.com/search?q=${enc(query)}&hl=en-GB"

    fun googleNewsUrl(query: String): String =
        "https://www.google.com/search?q=${enc(query)}&hl=en-GB&tbm=nws"

    fun bingUrl(query: String): String =
        "https://www.bing.com/search?q=${enc(query)}&form=QBLH&mkt=en-GB"

    fun duckUrl(query: String): String =
        "https://html.duckduckgo.com/html/?q=${enc(query)}"

    fun braveUrl(query: String): String =
        uk.pixelinteractor.app.scout.ScoutSearch.braveUrl(query)

    fun mojeekUrl(query: String): String =
        uk.pixelinteractor.app.scout.ScoutSearch.mojeekUrl(query)

    fun decodeUrl(href: String): String {
        return try {
            val uri = java.net.URI(href)
            val query = uri.query.orEmpty()
            fun param(name: String): String? {
                return query.split("&").mapNotNull {
                    val parts = it.split("=", limit = 2)
                    if (parts.size == 2 && parts[0] == name) URLDecoder.decode(parts[1], "UTF-8") else null
                }.firstOrNull()
            }
            param("uddg")?.let { return it }
            if (uri.path == "/url") param("q")?.let { return it }
            param("u")?.let { raw ->
                if (raw.startsWith("a1")) {
                    val decoded = String(Base64.getUrlDecoder().decode(pad(raw.substring(2))), Charsets.UTF_8)
                    if (decoded.startsWith("http")) return decoded
                }
            }
            href
        } catch (_: Exception) {
            href
        }
    }

    fun curateHits(hits: List<Hit>, filters: CurationEngine.Filters, rules: RuleBook, webOnly: Boolean): Pair<List<Hit>, String> {
        return curate(hits, filters, rules, interleaveSources = !webOnly)
    }

    private fun await(future: java.util.concurrent.Future<List<Hit>>): List<Hit> {
        return try {
            future.get(15, TimeUnit.SECONDS)
        } catch (_: Exception) {
            future.cancel(true)
            emptyList()
        }
    }

    private fun interleave(web: List<Hit>, wiki: List<Hit>, cross: List<Hit>): List<Hit> {
        val out = mutableListOf<Hit>()
        out += web.take(2)
        out += wiki.take(2)
        out += cross.take(1)
        val rest = (web.drop(2) + wiki.drop(2) + cross.drop(1))
        for (hit in rest) {
            if (out.size >= 8) break
            if (out.none { it.url == hit.url }) out += hit
        }
        return out.distinctBy { it.url }
    }

    private fun curate(
        hits: List<Hit>,
        filters: CurationEngine.Filters,
        rules: RuleBook,
        interleaveSources: Boolean
    ): Pair<List<Hit>, String> {
        val pool = hits.map { CurationEngine.Item(it.title, it.snippet, it.url, source = it.source) }
        val curated = CurationEngine.apply(pool, filters, rules, keep = pool.size.coerceAtLeast(1))
        val kept = curated.items.map { item -> Hit(item.title, item.url, item.snippet, item.source) }
        val ordered = if (interleaveSources) {
            interleave(
                kept.filter { it.source == "web" },
                kept.filter { it.source == "Wikipedia" },
                kept.filter { it.source == "Crossref" }
            )
        } else kept
        val report = if (filters.mustInclude.isNotEmpty() || filters.mustExclude.isNotEmpty()) curated.report else ""
        return ordered.take(5) to report
    }

    private fun crossref(query: String): List<Hit> {
        val raw = PageFetch.get("https://api.crossref.org/works?query=${enc(query)}&rows=5")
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

    private fun enc(query: String) = URLEncoder.encode(query, StandardCharsets.UTF_8)

    private fun pad(value: String): String {
        var out = value
        while (out.length % 4 != 0) out += "="
        return out
    }
}
