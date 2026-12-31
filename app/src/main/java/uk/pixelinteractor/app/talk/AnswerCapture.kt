package uk.pixelinteractor.app.talk

object AnswerCapture {
    fun usable(candidate: String, prompt: String, clipboardBefore: String): String? {
        val text = candidate.trim()
        if (text.length < 20) return null
        if (clipboardBefore.isNotBlank() && text == clipboardBefore.trim()) return null
        if (prompt.isNotBlank() && containsPrompt(text, prompt)) {
            val stripped = stripPrompt(text, prompt)
            return stripped.takeIf { it.length >= 20 && !containsPrompt(it, prompt) }
        }
        return text
    }

    fun settled(visible: String, previous: String, prompt: String, baseline: String): Boolean {
        if (visible.isBlank() || visible != previous) return false
        if (visible == baseline) return false
        val fresh = usable(visible, prompt, "") ?: return false
        return fresh.length >= 40 && fresh != baseline
    }

    fun itemText(reply: String, title: String, link: String): String {
        val lines = reply.lines()
        val start = lines.indexOfFirst { it.contains(title.take(24), ignoreCase = true) || (link.isNotBlank() && it.contains(link)) }
        if (start < 0) return reply.trim()
        val block = mutableListOf<String>()
        for (i in start until lines.size) {
            if (i > start && lines[i].matches(Regex("""^\d+[\).\]]\s+.*"""))) break
            block += lines[i]
        }
        return block.joinToString("\n").trim().ifBlank { reply.trim() }
    }

    fun subjectOf(title: String, text: String): String {
        val stop = setOf("the", "a", "an", "of", "and", "for", "to", "in", "on")
        val words = (title + " " + text).lowercase().replace(Regex("[^a-z0-9 ]"), " ")
            .split(Regex("\\s+")).filter { it.length > 3 && it !in stop }
        return words.firstOrNull() ?: "research"
    }

    private fun containsPrompt(text: String, prompt: String): Boolean {
        val needle = prompt.lineSequence().firstOrNull { it.startsWith("Question:") }?.removePrefix("Question:")?.trim().orEmpty()
        if (needle.length >= 8 && text.contains(needle, ignoreCase = true) && text.length < needle.length + 80) return true
        return prompt.length >= 20 && text.contains(prompt.take(60), ignoreCase = true) && text.length <= prompt.length + 40
    }

    private fun stripPrompt(text: String, prompt: String): String {
        var out = text
        prompt.lines().filter { it.isNotBlank() }.forEach { line ->
            out = out.replace(line, " ")
        }
        return out.replace(Regex("\\s+"), " ").trim()
    }
}
