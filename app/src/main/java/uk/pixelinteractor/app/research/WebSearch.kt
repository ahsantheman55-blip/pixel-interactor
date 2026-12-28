package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.net.PageFetch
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
        if (!html.ok && html.text.isBlank()) return emptyList()
        val parsed = parse(html.text)
        if (parsed.isNotEmpty()) return parsed
        return PageFetch.parseSearchHits(html.text, 20).map { Hit(it.first, it.second, "") }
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
