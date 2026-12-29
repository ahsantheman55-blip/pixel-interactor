package uk.pixelinteractor.app.research

object CurationRank {
    fun rank(
        items: List<FolderStore.Item>,
        question: String,
        criticalOnly: Boolean = false,
        typeOnly: String = "",
        serious: Boolean = false,
        shorter: Boolean = false,
        overviews: Boolean = false
    ): List<FolderStore.Item> {
        val words = FolderStore.tokens(question)
        return items.filter { item ->
            (!criticalOnly || item.label == "critical") &&
                (typeOnly.isBlank() || item.type == typeOnly)
        }.sortedWith(
            compareByDescending<FolderStore.Item> { it.pinned }
                .thenByDescending { relevance(it, words) }
                .thenByDescending { listenScore(it) }
                .thenByDescending { if (serious && it.label == "critical") 1 else 0 }
                .thenBy { if (shorter) it.text.length + it.title.length else 0 }
                .thenByDescending { if (overviews && it.label == "background") 1 else 0 }
        )
    }

    fun relevance(item: FolderStore.Item, words: List<String>): Int {
        val hay = FolderStore.tokens(item.title + " " + item.text + " " + item.subject)
        return words.count { word -> hay.any { it.startsWith(word) || word.startsWith(it) } }
    }

    fun listenScore(item: FolderStore.Item): Int = when (item.type) {
        "audio" -> 4
        "document" -> 3
        "article" -> 2
        "video" -> 1
        else -> 0
    }

    fun boxes(items: List<FolderStore.Item>, by: String): Map<String, List<FolderStore.Item>> {
        return items.groupBy {
            when (by) {
                "type" -> it.type.ifBlank { "other" }
                "session" -> it.session.ifBlank { "session" }
                else -> it.subject.ifBlank { "subject" }
            }
        }
    }

    fun why(item: FolderStore.Item, question: String): String {
        val score = relevance(item, FolderStore.tokens(question))
        val pin = if (item.pinned) " It is pinned first." else ""
        return "${item.title} is here because it matches $score question words, is a ${item.type} suited for listening, and is labelled ${item.label}.$pin"
    }
}
