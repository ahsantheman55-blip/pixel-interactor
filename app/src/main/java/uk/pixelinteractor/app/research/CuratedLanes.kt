package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.ShortItem

object CuratedLanes {
    val names = listOf(
        "documentaries",
        "business ideas",
        "case studies",
        "tips",
        "holiday destinations",
        "light research",
        "deep research",
        "complementary websites",
        "youtube",
        "long document"
    )

    fun laneOf(item: ShortItem): String {
        val hay = "${item.title} ${item.summary} ${item.url} ${item.source}".lowercase()
        return when {
            hay.contains("youtube") || hay.contains("documentary") || hay.contains("film") -> "documentaries"
            hay.contains("business") || hay.contains("startup") || hay.contains("company") -> "business ideas"
            hay.contains("case study") || hay.contains("case-study") -> "case studies"
            hay.contains("tip") || hay.contains("how to") || hay.contains("guide") -> "tips"
            hay.contains("holiday") || hay.contains("travel") || hay.contains("destination") -> "holiday destinations"
            hay.contains("gutenberg") || hay.contains("pdf") || hay.contains("book") || item.source == "gutenberg" -> "long document"
            item.source == "academic" || hay.contains("scholar") || hay.contains("journal") || hay.contains("edu") -> "deep research"
            hay.contains("wikipedia") || hay.contains("bbc") || item.source == "web" -> "complementary websites"
            else -> "light research"
        }
    }

    fun detectLane(text: String): String? {
        val value = text.lowercase()
        return when {
            value.contains("youtube") || value.contains("documentary") || value.contains("documentaries") -> "documentaries"
            value.contains("business") -> "business ideas"
            value.contains("case stud") -> "case studies"
            value.contains("tip") -> "tips"
            value.contains("holiday") || value.contains("destination") || value.contains("travel") -> "holiday destinations"
            value.contains("deep research") || value.contains("scholar") -> "deep research"
            value.contains("light research") -> "light research"
            value.contains("website") || value.contains("complement") -> "complementary websites"
            value.contains("long document") || value.contains("long page") || value.contains("scan") -> "long document"
            else -> names.firstOrNull { value.contains(it) }
        }
    }

    fun group(items: List<ShortItem>): Map<String, List<ShortItem>> {
        return items.groupBy { laneOf(it) }
    }

    fun spoken(items: List<ShortItem>): String {
        val grouped = group(items)
        val bits = mutableListOf("Here is the curated list.")
        names.forEach { lane ->
            val laneItems = grouped[lane].orEmpty()
            if (laneItems.isNotEmpty()) {
                bits += "$lane: ${laneItems.take(3).joinToString("; ") { it.title }}."
            }
        }
        bits += "Where do you want to go? You can stick with YouTube, documentaries, websites, a long document, or another lane."
        return bits.joinToString(" ")
    }

    fun narrow(items: List<ShortItem>, lane: String, category: String): List<ShortItem> {
        val words = OfflineJudge.tokens(category)
        return items.filter { item ->
            val inLane = lane.isBlank() || laneOf(item) == lane || (lane == "documentaries" && item.url.contains("youtube"))
            val hay = "${item.title} ${item.summary}".lowercase()
            val matches = words.isEmpty() || words.any { hay.contains(it) }
            inLane && matches
        }.ifEmpty {
            items.filter { lane.isBlank() || laneOf(it) == lane || (lane == "documentaries" && it.url.contains("youtube")) }
        }
    }
}
