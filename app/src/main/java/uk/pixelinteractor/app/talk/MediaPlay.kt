package uk.pixelinteractor.app.talk

import uk.pixelinteractor.app.research.BoxStore
import uk.pixelinteractor.app.youtube.YouTubeLinks

object MediaPlay {
    data class Plan(
        val kind: String,
        val spoken: String,
        val url: String = "",
        val file: String = "",
        val title: String = ""
    )

    fun plan(item: BoxStore.Item, online: Boolean): Plan {
        val youtube = YouTubeLinks.videoUrl(item.link) != null ||
            YouTubeLinks.playlistUrl(item.link) != null ||
            YouTubeLinks.channelUrl(item.link) != null
        if (item.localPath.isNotBlank() && !youtube) {
            return Plan("file", "Playing ${item.title} from the phone.", file = item.localPath, title = item.title)
        }
        if (youtube && !online) {
            return Plan("youtube-downloads", "Looking for ${item.title} in YouTube Downloads.", title = item.title, url = item.link)
        }
        if (youtube) {
            return Plan("youtube", "Opening ${item.title} in the YouTube app.", url = item.link, title = item.title)
        }
        if (item.link.isNotBlank()) {
            return Plan("link", "Opening ${item.title}.", url = item.link, title = item.title)
        }
        return Plan("missing", "I cannot play ${item.title}. The local copy is missing.")
    }

    fun match(items: List<BoxStore.Item>, topic: String, context: String): BoxStore.Item? {
        val hay = "$topic $context".lowercase()
        return items.maxByOrNull { item ->
            listOf(item.title, item.topic, item.why, item.text).count { hay.contains(it.lowercase()) && it.length > 3 }
        }?.takeIf { item ->
            listOf(item.title, item.topic).any { it.isNotBlank() && hay.contains(it.lowercase()) }
        } ?: items.firstOrNull { it.title.contains(topic, true) }
    }
}
