package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.ShortItem
import uk.pixelinteractor.app.store.SiteFeedback

object SourceGrader {
    data class Graded(val item: ShortItem, val grade: String, val score: Int, val reason: String)

    fun grade(item: ShortItem, topic: String, feedback: List<SiteFeedback> = emptyList()): Graded {
        val youtube = item.url.contains("youtube.com") || item.url.contains("youtu.be") || item.source == "youtube"
        val hay = "${item.title} ${item.summary} ${item.url}".lowercase()
        var score = 40
        val reasons = mutableListOf<String>()
        if (youtube) {
            if (hay.contains("documentary") || hay.contains("lecture") || hay.contains("bbc") || hay.contains("pbs") || hay.contains("crashcourse") || hay.contains("openlearn")) {
                score += 25
                reasons += "serious documentary or lecture channel"
            } else {
                score += 10
                reasons += "entertainment or general YouTube"
            }
        } else {
            val scholarly = listOf("edu", "ac.uk", "gov", "scholar", "jstor", "pubmed", "arxiv", "stanford", "gutenberg", "loc.gov", "bl.uk", "britannica", "ncbi", "cambridge", "oxford", "yale")
            if (scholarly.any { hay.contains(it) }) {
                score += 30
                reasons += "scholarly or institutional web source"
            } else if (hay.contains("wikipedia") || hay.contains("bbc.co.uk") || hay.contains("rnib")) {
                score += 18
                reasons += "plain reference or public source"
            } else {
                score += 8
                reasons += "general web page"
            }
        }
        val words = OfflineJudge.tokens(topic)
        val hits = words.count { hay.contains(it) }
        score += hits * 6
        if (hits > 0) reasons += "matches the topic words"
        val prior = feedback.lastOrNull { it.url.isNotBlank() && item.url.contains(hostOf(it.url)) || it.title.equals(item.title, true) }
        if (prior != null) {
            score += if (prior.liked) 20 else -20
            reasons += if (prior.liked) "you said this kind of site was good" else "you marked this kind of site as poor"
        }
        score = score.coerceIn(0, 100)
        val grade = when {
            score >= 80 -> "A"
            score >= 65 -> "B"
            score >= 50 -> "C"
            else -> "D"
        }
        val kind = if (youtube) "entertainment grade for YouTube" else "scholarly grade for the web"
        return Graded(item, grade, score, "$kind. ${reasons.joinToString(", ")}.")
    }

    fun rank(items: List<ShortItem>, topic: String, feedback: List<SiteFeedback>): List<Graded> {
        return items.map { grade(it, topic, feedback) }.sortedByDescending { it.score }
    }

    fun spokenTop(graded: List<Graded>): String {
        if (graded.isEmpty()) return "I have no findings to grade yet."
        val top = graded.filter { it.grade == "A" }
        val bits = mutableListOf<String>()
        if (top.isEmpty()) {
            bits += "Top grade A is scarce for this search. I will offer what exists."
        } else {
            bits += "Top grade A is available."
        }
        graded.take(5).forEachIndexed { index, item ->
            bits += "${index + 1}. ${item.item.title}. Grade ${item.grade}. ${item.reason}"
        }
        return bits.joinToString(" ")
    }

    private fun hostOf(url: String): String {
        return url.substringAfter("://").substringBefore("/").lowercase()
    }
}
