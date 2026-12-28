package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject

object SessionHandoff {
    data class Bookmark(
        val title: String = "",
        val url: String = "",
        val sections: List<String> = emptyList(),
        val index: Int = 0,
        val returnSaved: Boolean = false
    ) {
        val active: Boolean get() = title.isNotBlank() && url.isNotBlank()
        fun currentSection(): String = sections.getOrNull(index).orEmpty()
        fun excerpt(): String = currentSection().ifBlank { sections.firstOrNull().orEmpty() }.take(500)
    }

    @Volatile var current: Bookmark = Bookmark()
        private set

    fun saveArticle(article: WikipediaReader.Article, index: Int = 0): Bookmark {
        current = Bookmark(article.title, article.url, article.sections, index.coerceAtLeast(0), returnSaved = false)
        return current
    }

    fun markYoutubeHandoff(): Bookmark {
        if (!current.active) return current
        current = current.copy(returnSaved = true)
        return current
    }

    fun advance(): Bookmark {
        if (!current.active) return current
        val next = (current.index + 1).coerceAtMost((current.sections.size - 1).coerceAtLeast(0))
        current = current.copy(index = next)
        return current
    }

    fun previous(): Bookmark {
        if (!current.active) return current
        current = current.copy(index = (current.index - 1).coerceAtLeast(0))
        return current
    }

    fun restore(): Bookmark = current

    fun youtubeQuery(spokenTopic: String, articleTitle: String = current.title): String {
        val topic = spokenTopic.trim()
        if (topic.isNotBlank()) return topic
        if (articleTitle.isNotBlank()) return "$articleTitle university lecture"
        return ""
    }

    fun encode(bookmark: Bookmark = current): String {
        return JSONObject()
            .put("title", bookmark.title)
            .put("url", bookmark.url)
            .put("index", bookmark.index)
            .put("returnSaved", bookmark.returnSaved)
            .put("sections", JSONArray(bookmark.sections))
            .toString()
    }

    fun decode(raw: String): Bookmark {
        if (raw.isBlank()) return Bookmark()
        return try {
            val json = JSONObject(raw)
            val sections = json.optJSONArray("sections")
            Bookmark(
                title = json.optString("title"),
                url = json.optString("url"),
                sections = if (sections == null) emptyList() else (0 until sections.length()).map { sections.optString(it) },
                index = json.optInt("index"),
                returnSaved = json.optBoolean("returnSaved")
            )
        } catch (_: Exception) {
            Bookmark()
        }
    }

    fun load(raw: String) {
        current = decode(raw)
    }

    fun contextLine(): String {
        if (!current.active) return "No Wikipedia article is active."
        val saved = if (current.returnSaved) "A return bookmark is saved." else "No return bookmark is saved yet."
        return "Active Wikipedia article: ${current.title}. Current excerpt: ${current.excerpt()} $saved"
    }
}
