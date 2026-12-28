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

    fun page(items: List<ShortItem>, group: String, offset: Int, size: Int = 4): Pair<String, Int> {
        val groups = group(items)
        val chosen = when (group) {
            "audio" -> groups.audio
            "video" -> groups.video
            else -> groups.websites
        }
        if (chosen.isEmpty()) return "No $group items are collected." to offset
        val start = offset.coerceAtLeast(0)
        val slice = chosen.drop(start).take(size)
        val next = (start + slice.size).coerceAtMost(chosen.size)
        val spoken = if (slice.isEmpty()) {
            "That is the end of the $group list."
        } else {
            "$group ${start + 1} to $next of ${chosen.size}: ${slice.mapIndexed { i, item -> "${start + i + 1}. ${item.title}" }.joinToString("; ")}."
        }
        return spoken to next
    }

    fun readAll(items: List<ShortItem>): String {
        if (items.isEmpty()) return "No collected items yet."
        return items.mapIndexed { i, item -> "${i + 1}. ${item.title}" }.joinToString(". ")
    }

    fun applyListCommand(items: List<ShortItem>, command: String, kept: MutableSet<Int>): Pair<List<ShortItem>, String>? {
        val text = command.lowercase().trim()
        val number = Regex("""\d+""").find(text)?.value?.toIntOrNull()
        return when {
            (text.startsWith("keep item ") || text.startsWith("keep ")) && number != null -> {
                if (number in 1..items.size) kept += number
                items to "Kept item $number."
            }
            (text.startsWith("drop item ") || text.startsWith("drop ")) && number != null -> {
                kept -= number
                val next = items.filterIndexed { index, _ -> index + 1 != number }
                next to "Dropped item $number."
            }
            text.contains("sort by title") -> items.sortedBy { it.title.lowercase() } to "Sorted by title."
            text.contains("only websites") -> group(items).websites to "Only websites."
            text.contains("only audio") -> group(items).audio to "Only audio."
            text.contains("only video") -> group(items).video to "Only video."
            text.contains("read kept") -> {
                val chosen = items.filterIndexed { index, _ -> kept.isEmpty() || (index + 1) in kept }
                chosen to if (chosen.isEmpty()) "No kept items." else chosen.joinToString(". ") { it.title }
            }
            else -> null
        }
    }

    private fun speakGroup(items: List<ShortItem>): String {
        if (items.isEmpty()) return "none found yet"
        val extra = if (items.size > 4) " Say more websites, more audio, more video, or read all for the rest." else ""
        return items.take(4).joinToString("; ") { it.title } + extra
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
