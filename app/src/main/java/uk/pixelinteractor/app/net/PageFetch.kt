package uk.pixelinteractor.app.net

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

object PageFetch {
    data class Result(val ok: Boolean, val text: String, val error: String = "", val blocked: Boolean = false)

    const val MOBILE_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.6099.144 Mobile Safari/537.36"

    fun get(url: String, timeoutMs: Int = 12000, userAgent: String = "Watson/0.8.6 (Android; blind-accessible research companion)"): Result {
        return try {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "en-GB,en;q=0.8")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            val charset = charsetOf(connection, bytes)
            val body = String(bytes, charset)
            connection.disconnect()
            val blocked = HtmlDeclutter.blockedReason(body) != null
            when {
                blocked -> Result(false, body, HtmlDeclutter.blockedReason(body) ?: "The site blocked fetching.", true)
                code in 200..299 -> Result(true, body)
                else -> Result(false, body, "The site answered $code.")
            }
        } catch (e: Exception) {
            Result(false, "", e.message ?: "The network request failed.")
        }
    }

    fun visibleText(html: String): String = HtmlDeclutter.visibleText(html)

    fun extractArticle(html: String, url: String = ""): HtmlDeclutter.Article = HtmlDeclutter.extract(html, url)

    fun extractLinks(html: String, baseUrl: String, limit: Int = 40): List<Pair<String, String>> {
        val hits = mutableListOf<Pair<String, String>>()
        val doc = org.jsoup.Jsoup.parse(html, baseUrl)
        for (link in doc.select("a[href]")) {
            val href = link.absUrl("href").ifBlank { link.attr("href") }
            val title = link.text().ifBlank { href }
            if (href.startsWith("http") && title.length > 2) hits += title to href
            if (hits.size >= limit) break
        }
        return hits.distinctBy { it.second }
    }

    fun searchDuckDuckGo(query: String): Result {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        return get("https://html.duckduckgo.com/html/?q=$encoded")
    }

    fun parseSearchHits(html: String, limit: Int = 10): List<Pair<String, String>> {
        if (HtmlDeclutter.blockedReason(html) != null) return emptyList()
        val hits = mutableListOf<Pair<String, String>>()
        val doc = org.jsoup.Jsoup.parse(html, "https://html.duckduckgo.com/")
        for (link in doc.select("a.result__a")) {
            val href = decodeDuckHref(link.attr("href"))
            val title = link.text()
            if (title.isNotBlank() && href.startsWith("http")) hits += title to href
            if (hits.size >= limit) break
        }
        if (hits.isEmpty()) {
            for (link in doc.select("a[href]")) {
                val href = decodeDuckHref(link.attr("href"))
                val title = link.text()
                if (title.length > 8 && href.startsWith("http") && !href.contains("duckduckgo.com")) {
                    hits += title to href
                }
                if (hits.size >= limit) break
            }
        }
        return hits
    }

    private fun decodeDuckHref(raw: String): String {
        val cleaned = raw.replace("&amp;", "&")
        val uddg = Regex("""[?&]uddg=([^&]+)""").find(cleaned)?.groupValues?.get(1)
        return if (uddg != null) java.net.URLDecoder.decode(uddg, "UTF-8") else cleaned
    }

    private fun charsetOf(connection: HttpURLConnection, bytes: ByteArray): Charset {
        val type = connection.contentType.orEmpty()
        val declared = Regex("charset=([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE).find(type)?.groupValues?.get(1)
        if (!declared.isNullOrBlank()) {
            return try {
                Charset.forName(declared)
            } catch (_: Exception) {
                StandardCharsets.UTF_8
            }
        }
        val head = String(bytes.take(400).toByteArray(), StandardCharsets.ISO_8859_1)
        val meta = Regex("charset=([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)
        if (!meta.isNullOrBlank()) {
            return try {
                Charset.forName(meta)
            } catch (_: Exception) {
                StandardCharsets.UTF_8
            }
        }
        return StandardCharsets.UTF_8
    }
}
