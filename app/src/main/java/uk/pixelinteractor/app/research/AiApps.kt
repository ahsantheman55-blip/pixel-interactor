package uk.pixelinteractor.app.research

object AiApps {
    data class App(val name: String, val packages: List<String>)

    val order = listOf(
        App("Grok", listOf("ai.x.grok")),
        App("Gemini", listOf("com.google.android.apps.bard", "com.google.android.apps.gemini")),
        App("Claude", listOf("com.anthropic.claude")),
        App("ChatGPT", listOf("com.openai.chatgpt")),
        App("Perplexity", listOf("ai.perplexity.app.android"))
    )

    fun named(raw: String): App? {
        uk.pixelinteractor.app.talk.AskRoute.named(raw)?.let { return it }
        val lower = raw.lowercase()
        return order.firstOrNull { lower.contains(it.name.lowercase()) }
    }

    fun nextAfter(name: String): App? {
        val index = order.indexOfFirst { it.name.equals(name, true) }
        return order.getOrNull(index + 1)
    }

    fun prompt(question: String, heldTitles: List<String> = emptyList()): String {
        val held = if (heldTitles.isEmpty()) "No sources are held yet."
        else "Already held, do not repeat: ${heldTitles.take(12).joinToString("; ")}."
        return buildString {
            appendLine("Please answer this research question with a clear numbered list of resources.")
            appendLine("For each item give title, author or source, kind, and link.")
            appendLine("Question: ${question.trim()}")
            append(held)
        }
    }

    data class Found(val title: String, val source: String, val kind: String, val link: String, val label: String)

    fun parseReply(reply: String): List<Found> {
        val lines = reply.lines().map { it.trim() }.filter { it.isNotBlank() }
        val items = mutableListOf<Found>()
        var current = StringBuilder()
        fun flush() {
            val block = current.toString().trim()
            current = StringBuilder()
            if (block.isBlank()) return
            val link = Regex("""https?://\S+""").find(block)?.value?.trimEnd('.', ',', ')') ?: ""
            val title = block.lineSequence().first().replace(Regex("""^\d+[\).\]]\s*"""), "").take(120)
            val source = Regex("""(?i)(?:author|source)\s*[:\-]\s*(.+)""").find(block)?.groupValues?.get(1)?.take(80).orEmpty()
            val kind = Regex("""(?i)(?:kind|type)\s*[:\-]\s*(.+)""").find(block)?.groupValues?.get(1)?.take(40)
                ?: FolderStore.typeOf(link, block)
            val label = Regex("""(?i)\b(critical|biography|background|original work|primary|other)\b""").find(block)?.groupValues?.get(1)
                ?: FolderStore.labelOf(block)
            if (title.length >= 3) items += Found(title, source, kind, link, FolderStore.labelOf(block, label))
        }
        lines.forEach { line ->
            if (line.matches(Regex("""^\d+[\).\]]\s+.*"""))) {
                flush()
                current.appendLine(line)
            } else if (current.isNotEmpty()) {
                current.appendLine(line)
            }
        }
        flush()
        if (items.isEmpty() && reply.trim().length >= 20) {
            val title = reply.lineSequence().firstOrNull { it.isNotBlank() }?.take(80) ?: "Answer"
            items += Found(title, "", "article", "", FolderStore.labelOf(reply))
        }
        return items
    }

    fun limitReached(reply: String): Boolean {
        val lower = reply.lowercase()
        return listOf("limit reached", "rate limit", "too many requests", "try again later", "quota").any { lower.contains(it) }
    }
}
