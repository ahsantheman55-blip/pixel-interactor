package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.talk.ResearchSearch
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object WebSearch {
    data class Hit(val title: String, val url: String, val snippet: String)

    fun queryFrom(raw: String): String? {
        val text = RequestCleaner.cleanUtterance(raw)
        val lower = text.lowercase()
        return when {
            lower.startsWith("web search for ") -> text.substring(15).trim()
            lower.startsWith("search the web for ") -> text.substring(19).trim()
            lower.startsWith("search the web ") -> text.substring(15).trim()
            else -> null
        }
    }

    fun search(query: String): List<Hit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val lite = PageFetch.get("https://lite.duckduckgo.com/lite/?q=$encoded")
        val html = if (lite.ok && lite.text.isNotBlank()) lite else PageFetch.searchDuckDuckGo(query)
        if (html.ok || html.text.isNotBlank()) {
            val parsed = parse(html.text)
            val kept = keepEngine(parsed.ifEmpty { PageFetch.parseSearchHits(html.text, 20).map { Hit(it.first, it.second, "") } }, query)
            if (kept.isNotEmpty()) return kept
        }
        val bingHits = keepEngine(bing(query), query)
        if (bingHits.isNotEmpty()) return bingHits
        return keepEngine(mwmbl(query), query)
    }

    fun bing(query: String): List<Hit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val url = "https://www.bing.com/search?q=$encoded&form=QBLH&mkt=en-GB"
        val html = PageFetch.get(url, userAgent = PageFetch.MOBILE_CHROME_UA)
        if (html.text.isBlank()) return emptyList()
        return parseBing(html.text)
    }

    fun mwmbl(query: String): List<Hit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val raw = PageFetch.get("https://api.mwmbl.org/api/v1/search/?s=$encoded", timeoutMs = 6000)
        if (raw.text.isBlank()) return emptyList()
        return try {
            val array = org.json.JSONArray(raw.text)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val url = item.optString("url")
                val title = item.optJSONArray("title")?.optJSONObject(0)?.optString("value").orEmpty()
                    .ifBlank { item.optString("title") }
                val snippet = item.optJSONArray("extract")?.optJSONObject(0)?.optString("value").orEmpty()
                if (title.isBlank() || !url.startsWith("http")) null else Hit(title, url, snippet)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun keepEngine(hits: List<Hit>, query: String): List<Hit> {
        if (hits.isEmpty()) return emptyList()
        val kept = hits.filter { relevant(it, query) }
        if (kept.size * 3 < hits.size) return emptyList()
        return onePerHost(kept)
    }

    fun relevant(hit: Hit, query: String): Boolean {
        val hay = "${hit.title} ${hit.snippet} ${hit.url}".lowercase()
        val keys = RequestCleaner.keywords(query).split(Regex("\\s+")).filter { it.length >= 3 }
        if (keys.isEmpty()) return true
        return keys.any { key ->
            hay.contains(key) || (key.length >= 5 && hay.contains(key.take(5)))
        }
    }

    fun onePerHost(hits: List<Hit>): List<Hit> {
        val seen = mutableSetOf<String>()
        return hits.filter { hit ->
            val host = try {
                java.net.URI(hit.url).host.orEmpty().lowercase().removePrefix("www.")
            } catch (_: Exception) {
                hit.url
            }
            host.isNotBlank() && seen.add(host)
        }
    }

    fun parseBing(html: String): List<Hit> {
        if (html.isBlank()) return emptyList()
        val hits = mutableListOf<Hit>()
        val doc = org.jsoup.Jsoup.parse(html, "https://www.bing.com/")
        for (item in doc.select("li.b_algo")) {
            val heading = item.selectFirst("h2, [role=heading]")
            val title = heading?.text()?.trim().orEmpty()
            val link = item.selectFirst(".b_algoheader a[href]")
                ?: item.selectFirst("h2 a[href]")
                ?: item.selectFirst("a.tilk[href]")
                ?: item.selectFirst("a[href]")
            val href = ResearchSearch.decodeUrl(link?.absUrl("href").orEmpty().ifBlank { link?.attr("href").orEmpty() })
            val snippet = item.selectFirst(".b_caption, p")?.text()?.trim().orEmpty()
            if (title.length > 2 && href.startsWith("http") && !href.contains("bing.com")) {
                hits += Hit(title, href, snippet)
            }
            if (hits.size >= 20) break
        }
        return hits.distinctBy { it.url }
    }

    fun parse(html: String): List<Hit> {
        if (html.isBlank()) return emptyList()
        val hits = mutableListOf<Hit>()
        val doc = org.jsoup.Jsoup.parse(html, "https://lite.duckduckgo.com/")
        for (link in doc.select("a[href]")) {
            val href = decode(link.attr("href").ifBlank { link.absUrl("href") })
            val title = link.text().trim()
            if (title.length > 3 && href.startsWith("http") && !href.contains("duckduckgo.com")) {
                hits += Hit(title, href, "")
            }
            if (hits.size >= 30) break
        }
        return hits.distinctBy { it.url }
    }

    fun searchUrl(query: String): String {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        return "https://lite.duckduckgo.com/lite/?q=$encoded"
    }

    private fun decode(href: String): String {
        val uddg = Regex("""[?&]uddg=([^&]+)""").find(href)?.groupValues?.get(1)
        return if (uddg != null) java.net.URLDecoder.decode(uddg, "UTF-8") else href
    }
}
