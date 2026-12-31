package uk.pixelinteractor.app.research

object ResourcePick {
    data class Resource(val title: String, val url: String, val kind: String)

    fun kindOf(url: String, label: String = ""): String {
        val hay = "$url $label".lowercase()
        return when {
            hay.contains(".pdf") -> "document"
            hay.contains(".epub") || hay.contains(".doc") -> "document"
            hay.contains(".mp3") || hay.contains("audio") -> "audio"
            hay.contains("youtube") || hay.contains(".mp4") -> "video"
            else -> "article"
        }
    }

    fun counts(items: List<Resource>): String {
        val docs = items.count { it.kind == "document" }
        val audio = items.count { it.kind == "audio" }
        val video = items.count { it.kind == "video" }
        val articles = items.count { it.kind == "article" }
        return "Here I count $docs documents, $audio audio, $video videos and $articles articles."
    }

    fun filter(items: List<Resource>, only: String): List<Resource> =
        if (only.isBlank()) items else items.filter { it.kind == only }

    fun matchTitle(items: List<Resource>, words: String): List<Resource> {
        val q = words.lowercase()
        return items.filter { it.title.lowercase().contains(q) }
    }
}
