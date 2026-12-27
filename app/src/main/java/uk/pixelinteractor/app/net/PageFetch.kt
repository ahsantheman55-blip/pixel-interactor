package uk.pixelinteractor.app.net

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object PageFetch {
    data class Result(val ok: Boolean, val text: String, val error: String = "")

    fun get(url: String, timeoutMs: Int = 12000): Result {
        return try {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Watson/0.3 (Android; voice navigator)")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            connection.disconnect()
            if (code in 200..299) Result(true, body) else Result(false, "", "The site answered $code.")
        } catch (e: Exception) {
            Result(false, "", e.message ?: "The network request failed.")
        }
    }

    fun visibleText(html: String): String {
        return html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("(?is)<noscript[^>]*>.*?</noscript>"), " ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>"), "\n")
            .replace(Regex("(?i)</h[1-6]>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun extractLinks(html: String, baseUrl: String, limit: Int = 40): List<Pair<String, String>> {
        val hits = mutableListOf<Pair<String, String>>()
        val pattern = Regex("""<a[^>]+href=["']([^"']+)["'][^>]*>(.*?)</a>""", RegexOption.IGNORE_CASE)
        for (match in pattern.findAll(html)) {
            val href = resolve(baseUrl, match.groupValues[1].replace("&amp;", "&"))
            val title = visibleText(match.groupValues[2]).ifBlank { href }
            if (href.startsWith("http") && title.length > 2) hits += title to href
            if (hits.size >= limit) break
        }
        return hits.distinctBy { it.second }
    }

    private fun resolve(baseUrl: String, href: String): String {
        if (href.startsWith("http")) return href
        if (href.startsWith("//")) return "https:$href"
        return try {
            URL(URL(baseUrl), href).toString()
        } catch (_: Exception) {
            href
        }
    }

    fun searchDuckDuckGo(query: String): Result {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        return get("https://html.duckduckgo.com/html/?q=$encoded")
    }

    fun parseSearchHits(html: String, limit: Int = 10): List<Pair<String, String>> {
        val hits = mutableListOf<Pair<String, String>>()
        val pattern = Regex(
            """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            RegexOption.IGNORE_CASE
        )
        for (match in pattern.findAll(html)) {
            val href = decodeDuckHref(match.groupValues[1])
            val title = visibleText(match.groupValues[2])
            if (title.isNotBlank() && href.startsWith("http")) {
                hits += title to href
            }
            if (hits.size >= limit) break
        }
        if (hits.isEmpty()) {
            val fallback = Regex("""<a[^>]+href="(https?://[^"]+)"[^>]*>(.*?)</a>""", RegexOption.IGNORE_CASE)
            for (match in fallback.findAll(html)) {
                val href = match.groupValues[1]
                val title = visibleText(match.groupValues[2])
                if (title.length > 8 && !href.contains("duckduckgo.com")) {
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
}
