package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.youtube.YouTubeLinks

object YoutubeSearch {
    data class Hit(
        val id: String,
        val title: String,
        val channel: String,
        val duration: String,
        val views: String
    ) {
        fun spoken(index: Int): String {
            val bits = mutableListOf("${index + 1}. $title")
            if (channel.isNotBlank()) bits += channel
            if (duration.isNotBlank()) bits += duration
            if (views.isNotBlank()) bits += views
            return bits.joinToString(", ")
        }

        fun watchUrl(): String = "https://www.youtube.com/watch?v=$id"
        fun embedUrl(startSeconds: Int = 0): String {
            val start = startSeconds.coerceAtLeast(0)
            return "https://www.youtube.com/embed/$id?autoplay=1&start=$start&playsinline=1"
        }
    }

    fun search(query: String): List<Hit> {
        val page = PageFetch.get(YouTubeLinks.searchUrl(query))
        if (!page.ok && page.text.isBlank()) return emptyList()
        if (looksBlocked(page.text)) return emptyList()
        return filterJunk(parse(page.text), query).take(40)
    }

    fun looksBlocked(html: String): Boolean {
        val value = html.lowercase()
        return value.contains("consent.youtube.com") ||
            value.contains("before you continue") ||
            value.contains("confirm you’re not a bot") ||
            value.contains("confirm you're not a bot") ||
            value.contains("unusual traffic")
    }

    fun parse(html: String): List<Hit> {
        val hits = mutableListOf<Hit>()
        val renderer = Regex(
            """"videoRenderer"\s*:\s*\{(.*?)"videoId"\s*:\s*"([A-Za-z0-9_-]{11})"(.*?)\}""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        // Prefer scanning videoId occurrences with nearby title text.
        val ids = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{11})"""").findAll(html).map { it.groupValues[1] }.distinct()
        for (id in ids) {
            val window = windowAround(html, id)
            val title = extractTitle(window)
            if (title.isBlank()) continue
            val channel = extractField(window, "ownerText")
                .ifBlank { extractField(window, "longBylineText") }
            val duration = extractField(window, "lengthText")
            val views = extractField(window, "viewCountText")
            hits += Hit(id, title, channel, duration, views)
            if (hits.size >= 40) break
        }
        if (hits.isEmpty()) {
            renderer.findAll(html).forEach { match ->
                val id = match.groupValues[2]
                hits += Hit(id, "YouTube video $id", "", "", "")
            }
        }
        return hits.distinctBy { it.id }
    }

    fun filterJunk(hits: List<Hit>, query: String): List<Hit> {
        val lectureLike = query.contains("lecture", true) ||
            query.contains("classical", true) ||
            query.contains("university", true)
        return hits.filter { hit ->
            val hay = "${hit.title} ${hit.duration} ${hit.channel}".lowercase()
            val shorts = hay.contains("shorts") || hit.duration == "0:15" || hit.duration == "0:30"
            val junk = hay.contains("tiktok") || hay.contains("#shorts")
            !(lectureLike && (shorts || junk))
        }
    }

    fun spokenList(hits: List<Hit>): String {
        if (hits.isEmpty()) return "No YouTube videos were found."
        return hits.take(5).mapIndexed { index, hit -> hit.spoken(index) }.joinToString(". ") +
            ". Say a number to open it."
    }

    private fun windowAround(html: String, id: String): String {
        val at = html.indexOf(id)
        if (at < 0) return ""
        val start = (at - 800).coerceAtLeast(0)
        val end = (at + 1200).coerceAtMost(html.length)
        return html.substring(start, end)
    }

    private fun extractTitle(window: String): String {
        val patterns = listOf(
            Regex(""""title"\s*:\s*\{\s*"runs"\s*:\s*\[\s*\{\s*"text"\s*:\s*"([^"]+)""""),
            Regex(""""title"\s*:\s*\{\s*"simpleText"\s*:\s*"([^"]+)""""),
            Regex(""""accessibility"\s*:\s*\{\s*"accessibilityData"\s*:\s*\{\s*"label"\s*:\s*"([^"]+)"""")
        )
        for (pattern in patterns) {
            val match = pattern.find(window) ?: continue
            val title = unescape(match.groupValues[1])
            if (title.length > 2) return title
        }
        return ""
    }

    private fun extractField(window: String, key: String): String {
        val pattern = Regex(""""$key"\s*:\s*\{\s*(?:"simpleText"\s*:\s*"([^"]+)"|"runs"\s*:\s*\[\s*\{\s*"text"\s*:\s*"([^"]+)")""")
        val match = pattern.find(window) ?: return ""
        return unescape(match.groupValues[1].ifBlank { match.groupValues[2] })
    }

    private fun unescape(raw: String): String {
        return raw.replace("\\u0026", "&").replace("\\\"", "\"").replace("\\n", " ").trim()
    }
}
