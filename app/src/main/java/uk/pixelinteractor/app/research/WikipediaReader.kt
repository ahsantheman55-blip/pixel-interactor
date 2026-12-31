package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject
import uk.pixelinteractor.app.net.PageFetch
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object WikipediaReader {
    const val USER_AGENT = "Watson/0.8.6 (Android; blind-accessible research companion)"
    const val HOME = "https://en.wikipedia.org/wiki/Main_Page"

    data class Article(
        val title: String,
        val url: String,
        val summary: String,
        val sections: List<String>
    )

    data class Candidate(val title: String, val snippet: String, val url: String)

    fun searchCandidates(topic: String): List<Candidate> {
        val encoded = URLEncoder.encode(topic, StandardCharsets.UTF_8)
        val raw = get("https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=30&format=json")
        return parseSearch(raw)
            .filter { candidate ->
                val hay = "${candidate.title} ${candidate.snippet}".lowercase()
                !hay.contains("disambiguation") && candidate.snippet.length >= 40
            }
            .take(30)
    }

    fun externalLinks(title: String): List<Candidate> {
        val encoded = URLEncoder.encode(title, StandardCharsets.UTF_8)
        val raw = get("https://en.wikipedia.org/w/api.php?action=query&prop=extlinks&ellimit=50&format=json&titles=$encoded")
        return parseExternalLinks(raw)
    }

    fun parseExternalLinks(raw: String): List<Candidate> {
        if (raw.isBlank()) return emptyList()
        return try {
            val pages = JSONObject(raw).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            val keys = pages.keys()
            val links = mutableListOf<Candidate>()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val array = page.optJSONArray("extlinks") ?: continue
                for (i in 0 until array.length()) {
                    val url = array.optJSONObject(i)?.optString("*").orEmpty()
                        .ifBlank { array.optJSONObject(i)?.optString("url").orEmpty() }
                    if (url.startsWith("http") && !url.contains("wikipedia.org") && !url.contains("wikimedia.org")) {
                        val host = RuleBook.hostOf(url)
                        links += Candidate(host.ifBlank { url }, url, url)
                    }
                }
            }
            links.distinctBy { it.url }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseSearch(raw: String): List<Candidate> {
        if (raw.isBlank()) return emptyList()
        return try {
            val hits = JSONObject(raw).optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
            (0 until hits.length()).mapNotNull { index ->
                val item = hits.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("title")
                if (title.isBlank()) return@mapNotNull null
                val snippet = item.optString("snippet").replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                Candidate(title, snippet, "https://en.wikipedia.org/wiki/${encodeTitle(title)}")
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun spokenCandidates(candidates: List<Candidate>): String {
        if (candidates.isEmpty()) return "No Wikipedia articles were found."
        return candidates.take(5).mapIndexed { index, candidate ->
            val snippet = candidate.snippet.take(140)
            "${index + 1}. ${candidate.title}${if (snippet.isBlank()) "" else " — $snippet"}"
        }.joinToString(". ") + ". Say a number to open it."
    }

    fun extractTopic(raw: String): String? {
        val text = normalise(raw)
        val patterns = listOf(
            Regex("""^go on wikipedia about (.+)$"""),
            Regex("""^go to wikipedia about (.+)$"""),
            Regex("""^open wikipedia about (.+)$"""),
            Regex("""^search wikipedia for (.+)$"""),
            Regex("""^wikipedia search for (.+)$"""),
            Regex("""^look up (.+) on wikipedia$"""),
            Regex("""^read about (.+) on wikipedia$"""),
            Regex("""^wikipedia about (.+)$"""),
            Regex("""^find (.+) on wikipedia$""")
        )
        for (pattern in patterns) {
            val match = pattern.find(text) ?: continue
            val topic = match.groupValues[1].trim()
            if (topic.isNotBlank()) return topic
        }
        if (RequestCleaner.mentionsWikipedia(text) &&
            text !in setOf("back to wikipedia", "back to the article", "return to the article")
        ) {
            val topic = RequestCleaner.topicFrom(raw)
            if (topic.isNotBlank()) return topic
        }
        return null
    }

    fun isHomeRequest(raw: String): Boolean {
        val text = normalise(raw)
        return text in setOf(
            "go on wikipedia", "go to wikipedia", "open wikipedia", "wikipedia",
            "wiki pedia", "wikipedian", "open wiki pedia"
        ) || RequestCleaner.isWikiHome(raw)
    }

    fun lookup(topic: String): Article? {
        val title = openSearch(topic).firstOrNull() ?: topic.trim()
        if (title.isBlank()) return null
        val summaryJson = get("https://en.wikipedia.org/api/rest_v1/page/summary/${encodeTitle(title)}")
        val summary = parseSummary(summaryJson)
        val extractJson = get(
            "https://en.wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1&redirects=1&format=json&titles=${encodeTitle(title)}"
        )
        val extract = parseExtract(extractJson).ifBlank { summary?.extract.orEmpty() }
        val sections = sectionsFromExtract(extract)
        val resolvedTitle = summary?.title ?: title
        val url = summary?.url ?: "https://en.wikipedia.org/wiki/${encodeTitle(resolvedTitle)}"
        val opening = openingSentences(summary?.extract?.ifBlank { extract } ?: extract)
        if (opening.isBlank() && sections.isEmpty()) {
            val page = PageFetch.get(url)
            if (!page.ok) return null
            val article = PageFetch.extractArticle(page.text, url)
            val fallbackSections = sectionsFromExtract(article.text)
            return Article(resolvedTitle, url, openingSentences(article.text), fallbackSections)
        }
        return Article(resolvedTitle, url, opening, sections.ifEmpty { listOf(opening) })
    }

    fun openSearch(topic: String): List<String> {
        val encoded = URLEncoder.encode(topic, StandardCharsets.UTF_8)
        return parseOpenSearch(get("https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=3&format=json"))
    }

    fun parseOpenSearch(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val titles = array.optJSONArray(1) ?: return emptyList()
            (0 until titles.length()).mapNotNull { titles.optString(it).takeIf { title -> title.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    data class Summary(val title: String, val extract: String, val url: String)

    fun parseSummary(raw: String): Summary? {
        if (raw.isBlank()) return null
        return try {
            val json = JSONObject(raw)
            val title = json.optString("title")
            val extract = json.optString("extract")
            val url = json.optJSONObject("content_urls")
                ?.optJSONObject("desktop")
                ?.optString("page")
                .orEmpty()
                .ifBlank { if (title.isBlank()) "" else "https://en.wikipedia.org/wiki/${encodeTitle(title)}" }
            if (title.isBlank() && extract.isBlank()) null else Summary(title.ifBlank { "Wikipedia" }, extract, url)
        } catch (_: Exception) {
            null
        }
    }

    fun parseExtract(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val pages = JSONObject(raw).optJSONObject("query")?.optJSONObject("pages") ?: return ""
            val keys = pages.keys()
            if (!keys.hasNext()) return ""
            pages.optJSONObject(keys.next())?.optString("extract").orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun sectionsFromExtract(extract: String): List<String> {
        if (extract.isBlank()) return emptyList()
        val parts = extract.split(Regex("""\n{2,}""")).map { it.trim() }.filter { it.length > 40 }
        if (parts.isNotEmpty()) return parts
        return extract.split(Regex("""(?<=[.!?])\s+""")).map { it.trim() }.filter { it.length > 40 }
            .chunked(3)
            .map { it.joinToString(" ") }
    }

    fun openingSentences(text: String, count: Int = 3): String {
        val sentences = text.split(Regex("""(?<=[.!?])\s+""")).map { it.trim() }.filter { it.isNotBlank() }
        return sentences.take(count).joinToString(" ").ifBlank { text.take(400) }
    }

    private fun encodeTitle(title: String): String {
        return URLEncoder.encode(title.trim().replace(" ", "_"), StandardCharsets.UTF_8).replace("+", "%20")
    }

    private fun normalise(raw: String): String {
        return raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun get(url: String): String {
        return try {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json,text/plain,*/*")
                setRequestProperty("Accept-Language", "en-GB,en;q=0.8")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            connection.disconnect()
            if (code in 200..299) body else ""
        } catch (_: Exception) {
            ""
        }
    }
}
