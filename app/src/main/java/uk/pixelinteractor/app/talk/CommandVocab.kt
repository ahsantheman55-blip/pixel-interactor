package uk.pixelinteractor.app.talk

object CommandVocab {
    data class Intent(val name: String, val phrases: List<String>)

    @Volatile
    private var loaded: List<Intent> = emptyList()

    fun load(text: String) {
        val intents = mutableListOf<Intent>()
        var name = ""
        val phrases = mutableListOf<String>()
        fun flush() {
            if (name.isNotBlank() && phrases.isNotEmpty()) {
                intents += Intent(name, phrases.sortedByDescending { it.length })
            }
            phrases.clear()
        }
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("==")) return@forEach
            val split = trimmed.indexOf(':')
            if (split > 0 && trimmed.substring(0, split).all { it.isUpperCase() || it == ' ' || it == '-' || it == '(' || it == ')' }) {
                flush()
                name = trimmed.substring(0, split).trim()
                trimmed.substring(split + 1).split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { phrases += it }
            }
        }
        flush()
        loaded = intents
    }

    fun ready(): Boolean = loaded.isNotEmpty()

    fun match(raw: String): String? {
        val text = Watson10.stripFiller(raw)
        if (text.isBlank() || loaded.isEmpty()) return null
        var best: Pair<String, Int>? = null
        loaded.forEach { intent ->
            intent.phrases.forEach { phrase ->
                val p = Watson10.normal(phrase.replace("[number]", " ").replace("[AI]", " ").replace("[app]", " ").replace("[name]", " ").replace("[folder]", " "))
                if (p.isBlank()) return@forEach
                if (text == p || text.startsWith("$p ") || Watson10.wholeWord(text, p)) {
                    val score = p.length
                    if (best == null || score > best!!.second) best = intent.name to score
                }
            }
        }
        return best?.first
    }

    fun matchWithMoby(raw: String, synonyms: (String) -> List<String>): String? {
        match(raw)?.let { return it }
        val words = Watson10.stripFiller(raw).split(" ").filter { it.isNotBlank() }
        if (words.isEmpty()) return null
        val rewritten = words.map { word ->
            val syn = synonyms(word)
            syn.firstOrNull { candidate -> match(candidate) != null } ?: word
        }.joinToString(" ")
        if (rewritten == words.joinToString(" ")) return null
        return match(rewritten)
    }
}
