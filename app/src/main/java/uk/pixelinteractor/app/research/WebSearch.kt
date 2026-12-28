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
            if (parsed.isNotEmpty()) return parsed
            val fallback = PageFetch.parseSearchHits(html.text, 20).map { Hit(it.first, it.second, "") }
            if (fallback.isNotEmpty()) return fallback
        }
        return bing(query)
    }

    fun bing(query: String): List<Hit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val url = "https://www.bing.com/search?q=$encoded&setlang=en-GB&cc=GB"
        val html = PageFetch.get(url, userAgent = PageFetch.MOBILE_CHROME_UA)
        if (html.text.isBlank()) return emptyList()
        return parseBing(html.text)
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
