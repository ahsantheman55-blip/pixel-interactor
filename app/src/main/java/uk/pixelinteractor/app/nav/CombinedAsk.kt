package uk.pixelinteractor.app.nav

object CombinedAsk {
    data class Parts(
        val note: Boolean,
        val plan: Boolean,
        val deep: Boolean,
        val light: Boolean,
        val curation: Boolean,
        val music: Boolean,
        val topic: String
    )

    fun parse(raw: String): Parts? {
        val text = raw.lowercase()
        val note = text.contains("take a note") || text.contains("make a note") || text.contains("note here")
        val plan = text.contains("make a plan") || text.contains("make plan")
        val deep = text.contains("deep research")
        val light = text.contains("light research")
        val curation = text.contains("curat")
        val music = text.contains("music search") || text.contains("search music") || text.contains("music genre") || text.contains("switch to ")
        val count = listOf(note, plan, deep, light, curation, music).count { it }
        if (count < 2 && !(note && text.contains("here"))) return null
        val topic = text
            .replace("take a note here", " ")
            .replace("take a note", " ")
            .replace("make a note here", " ")
            .replace("make a note", " ")
            .replace("make a plan", " ")
            .replace("deep research", " ")
            .replace("light research", " ")
            .replace("music search", " ")
            .replace("and", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return Parts(note, plan, deep, light, curation, music, topic.ifBlank { raw })
    }
}
