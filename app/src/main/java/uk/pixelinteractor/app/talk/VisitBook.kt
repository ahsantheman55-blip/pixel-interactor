package uk.pixelinteractor.app.talk

import java.io.File

class VisitBook(private val file: File) {
    data class Visit(val topic: String, val url: String, val title: String)

    fun remember(topic: String, url: String, title: String) {
        if (url.isBlank()) return
        val line = listOf(topic.ifBlank { "visit" }, url, title).joinToString("\t")
        try {
            file.appendText(line + "\n")
        } catch (_: Exception) {
        }
    }

    fun earlier(url: String): Visit? {
        if (!file.exists() || url.isBlank()) return null
        return try {
            file.readLines().mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < 2) null else Visit(parts[0], parts[1], parts.getOrElse(2) { "" })
            }.lastOrNull { it.url == url }
        } catch (_: Exception) {
            null
        }
    }

    fun mention(url: String): String {
        val hit = earlier(url) ?: return ""
        return "You visited this before, under ${hit.topic}."
    }
}
