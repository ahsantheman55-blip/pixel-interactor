package uk.pixelinteractor.app.reading

import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.store.ShortItem

object ReadingCore {
    fun judgeMinutes(text: String): Int {
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
        return when {
            words < 120 -> 1
            words < 280 -> 2
            words < 500 -> 3
            words < 800 -> 4
            else -> 5
        }
    }

    fun isLong(text: String): Boolean = judgeMinutes(text) >= 3

    fun salient(text: String, topic: String, limit: Int = 6): String {
        val words = topic.lowercase().split(Regex("\\s+")).filter { it.length > 3 }
        val sentences = text.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length > 40 }
        val ranked = sentences.sortedByDescending { sentence ->
            words.count { sentence.lowercase().contains(it) }
        }
        return ranked.take(limit).joinToString(" ").ifBlank { text.take(500) }
    }

    fun fetchReadable(url: String): Pair<Boolean, String> {
        val fetched = PageFetch.get(url)
        if (!fetched.ok) return false to fetched.error.ifBlank { "The site returned no readable text." }
        val article = PageFetch.extractArticle(fetched.text, url)
        if (!article.ok) return false to article.reason
        return true to article.text.take(20000)
    }

    fun fetchArticle(url: String): HtmlFetch {
        val fetched = PageFetch.get(url)
        if (!fetched.ok) return HtmlFetch(false, "", emptyList(), fetched.error.ifBlank { "The site returned no readable text." })
        val article = PageFetch.extractArticle(fetched.text, url)
        return HtmlFetch(article.ok, article.text, article.paragraphs, article.reason)
    }

    data class HtmlFetch(val ok: Boolean, val text: String, val paragraphs: List<String>, val reason: String)

    fun fetchHtml(url: String): Pair<Boolean, String> {
        val fetched = PageFetch.get(url)
        if (!fetched.ok) return false to fetched.error
        return true to fetched.text
    }

    fun stocktake(topic: String, consulted: Int, read: Int, youtube: Int): String {
        return "Stocktaking for $topic. Consulted $consulted sources. Read $read items. YouTube references stored: $youtube. Nothing in this catalogue is dropped to make room for a short list."
    }

    fun inferMode(text: String): String {
        val value = text.lowercase()
        return when {
            value.contains("same song") || value.contains("on repeat") || value.contains("intense relax") -> "intense relaxation"
            value.contains("anything") || value.contains("loose") || value.contains("half decent") || value.contains("half-decent") -> "loose relaxation"
            value.contains("switch") || value.contains("collect ideas") -> "switching"
            value.contains("deep research") || value.contains("research") -> "deep research"
            value.contains("android setting") -> "android settings"
            value.contains("collect idea") -> "collecting ideas"
            else -> "deep study"
        }
    }

    fun starterResources(topic: String): List<ShortItem> {
        val q = topic.ifBlank { "study" }
        return listOf(
            ShortItem("Wikipedia: $q", "A plain article with headings, useful as a first map.", "https://en.wikipedia.org/wiki/${q.replace(" ", "_")}", "article"),
            ShortItem("Project Gutenberg search: $q", "Public-domain books and old texts.", "https://www.gutenberg.org/ebooks/search/?query=${q.replace(" ", "+")}", "book"),
            ShortItem("YouTube search: $q", "Titles and links only. Watson does not press YouTube controls.", "https://www.youtube.com/results?search_query=${q.replace(" ", "+")}", "youtube"),
            ShortItem("Blog and essay search: $q", "Varied web writing to compare with the article.", "https://en.wikipedia.org/wiki/Special:Search?search=${q.replace(" ", "+")}", "blog")
        )
    }
}
