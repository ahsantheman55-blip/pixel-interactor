package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.ShortItem

object ResearchBrief {
    data class Groups(
        val websites: List<ShortItem>,
        val audio: List<ShortItem>,
        val video: List<ShortItem>
    )

    fun group(items: List<ShortItem>): Groups {
        val video = items.filter { isVideo(it) }
        val audio = items.filter { isAudio(it) && !isVideo(it) }
        val websites = items.filter { !isVideo(it) && !isAudio(it) }
        return Groups(websites, audio, video)
    }

    fun spoken(topic: String, items: List<ShortItem>): String {
        val groups = group(items)
        val bits = mutableListOf("Research brief on $topic.")
        bits += "Websites: ${speakGroup(groups.websites)}."
        bits += "Audio: ${speakGroup(groups.audio)}."
        bits += "Video: ${speakGroup(groups.video)}."
        bits += "You can ask a question about this brief, choose websites, audio, or video, or say read the first one."
        return bits.joinToString(" ")
    }

    fun answer(question: String, brief: String, pages: List<String>): String {
        val hay = (listOf(brief) + pages).joinToString(" ")
        val words = OfflineJudge.tokens(question)
        val sentences = hay.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length > 30 }
        val ranked = sentences.sortedByDescending { sentence ->
            words.count { sentence.lowercase().contains(it) }
        }.filter { sentence -> words.any { sentence.lowercase().contains(it) } }
        if (ranked.isEmpty()) {
            return "I checked the brief and the fetched pages. I could not find a direct answer to that question in what I have read so far."
        }
        return "From the brief and the pages I have read: ${ranked.take(3).joinToString(" ")}"
    }

    private fun speakGroup(items: List<ShortItem>): String {
        if (items.isEmpty()) return "none found yet"
        return items.take(4).joinToString("; ") { it.title }
    }

    private fun isVideo(item: ShortItem): Boolean {
        val hay = "${item.url} ${item.source} ${item.title}".lowercase()
        return hay.contains("youtube.com") || hay.contains("youtu.be") || hay.contains("vimeo.com") || item.source == "youtube"
    }

    private fun isAudio(item: ShortItem): Boolean {
        val hay = "${item.url} ${item.source} ${item.title} ${item.summary}".lowercase()
        return hay.contains(".mp3") || hay.contains("podcast") || hay.contains("soundcloud") || hay.contains("audio")
    }
}
