package uk.pixelinteractor.app.youtube

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * YouTube is opened by public links only. This object does not press in-app buttons,
 * and it does not build History or Library addresses.
 */
object YouTubeLinks {
    private val videoId = Regex("""(?:v=|/shorts/|youtu\.be/)([A-Za-z0-9_-]{11})""")
    private val playlistId = Regex("""[?&]list=([A-Za-z0-9_-]+)""")

    fun searchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8)
        return "https://www.youtube.com/results?search_query=$encoded"
    }

    fun videoUrl(raw: String): String? {
        val id = videoId.find(raw)?.groupValues?.get(1) ?: return null
        return "https://www.youtube.com/watch?v=$id"
    }

    fun channelUrl(raw: String): String? {
        val text = raw.trim()
        val channel = Regex("""youtube\.com/(?:channel/|c/|@)([A-Za-z0-9._-]+)""").find(text) ?: return null
        return "https://www.youtube.com/${channel.value.substringAfter("youtube.com/")}"
    }

    fun playlistUrl(raw: String): String? {
        val id = playlistId.find(raw)?.groupValues?.get(1) ?: return null
        if (id.equals("HL", ignoreCase = true) || id.equals("WL", ignoreCase = true)) {
            return null
        }
        return "https://www.youtube.com/playlist?list=$id"
    }

    fun extractSearchQuery(command: String): String? {
        val patterns = listOf(
            Regex("""(?:search youtube for|youtube search(?: for)?|search on youtube for)\s+(.+)"""),
            Regex("""(?:open youtube search(?: for)?)\s+(.+)""")
        )
        for (pattern in patterns) {
            val match = pattern.find(command) ?: continue
            val query = match.groupValues[1].trim()
            if (query.isNotEmpty()) return query
        }
        return null
    }

    fun looksLikeHistoryOrLibrary(command: String): Boolean {
        val text = command.lowercase()
        return text.contains("watch later") || text.contains("watch history") ||
            text.contains("youtube history") || text.contains("youtube library") ||
            text.contains("you tube history") || text.contains("you tube library") ||
            text == "history" || text == "library" ||
            text.startsWith("open history") || text.startsWith("open library") ||
            text.startsWith("open youtube history") || text.startsWith("open youtube library")
    }
}
