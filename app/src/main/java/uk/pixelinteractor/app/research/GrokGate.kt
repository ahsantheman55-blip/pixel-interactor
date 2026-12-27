package uk.pixelinteractor.app.research

object GrokGate {
    fun refuses(text: String): Boolean {
        val normalised = text.lowercase()
            .replace("'", "")
            .replace("’", "")
        return normalised.contains("dont ring grok") ||
            normalised.contains("do not ring grok") ||
            normalised.contains("dont use grok") ||
            normalised.contains("do not use grok") ||
            normalised.contains("dont ask grok") ||
            normalised.contains("do not ask grok") ||
            normalised.contains("without grok") ||
            normalised.contains("no grok")
    }

    fun asksAgain(text: String): Boolean {
        val normalised = text.lowercase()
            .replace("'", "")
            .replace("’", "")
        if (refuses(normalised)) return false
        return normalised.contains("ring grok") ||
            normalised.contains("ask grok") ||
            normalised.contains("use grok")
    }
}
