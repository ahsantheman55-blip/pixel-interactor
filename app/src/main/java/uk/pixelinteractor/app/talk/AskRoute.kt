package uk.pixelinteractor.app.talk

import uk.pixelinteractor.app.research.AiApps
import uk.pixelinteractor.app.scout.LoopPunct

object AskRoute {
    private val leadIns = listOf(
        "watson please", "please watson", "hey watson", "ok watson", "okay watson",
        "can you please", "could you please", "would you please",
        "can you", "could you", "would you", "please", "watson", "now"
    ).sortedByDescending { it.length }

    private val aliases = listOf(
        "chat gpt" to "ChatGPT",
        "chat gbt" to "ChatGPT",
        "chatgpt" to "ChatGPT",
        "perplex city" to "Perplexity",
        "perplexity" to "Perplexity",
        "gemini" to "Gemini",
        "gemeni" to "Gemini",
        "jemini" to "Gemini",
        "jiminy" to "Gemini",
        "claude" to "Claude",
        "cloud ai" to "Claude",
        "claud" to "Claude",
        "grokk" to "Grok",
        "grock" to "Grok",
        "grog" to "Grok",
        "groc" to "Grok",
        "croak" to "Grok",
        "croc" to "Grok",
        "grok" to "Grok"
    ).sortedByDescending { it.first.length }

    fun stripLeadIns(raw: String): String {
        var text = raw.trim()
        var changed = true
        while (changed) {
            changed = false
            val lower = LoopPunct.normal(text)
            for (lead in leadIns) {
                if (lower == lead) return ""
                if (lower.startsWith("$lead ")) {
                    text = text.substring(text.lowercase().indexOf(lead) + lead.length).trim().trimStart(',', '.', ' ')
                    changed = true
                    break
                }
            }
        }
        return text.trim()
    }

    fun looksLikeAsk(raw: String): Boolean {
        val stripped = stripLeadIns(raw)
        val lower = LoopPunct.normal(stripped)
        if (lower.startsWith("question starts ")) {
            val rest = stripped.substring(stripped.lowercase().indexOf("question starts") + "question starts".length).trim()
            return looksLikeAsk(rest) || namedLoose(rest) != null
        }
        return lower.startsWith("ask ") || lower.startsWith("take this to ") || lower.startsWith("check this with ") ||
            (lower.contains(" ask ") && namedLoose(stripped) != null)
    }

    fun rewrite(raw: String): String {
        if (!looksLikeAsk(raw)) return raw.trim()
        var text = stripLeadIns(raw)
        val lower = LoopPunct.normal(text)
        if (lower.startsWith("question starts ")) {
            text = text.substring(text.lowercase().indexOf("question starts") + "question starts".length).trim()
        }
        if (lower.startsWith("search ask ")) {
            text = text.replace(Regex("""(?i)^search\s+"""), "")
        }
        return normalizeNames(text)
    }

    fun rewriteIfAsk(raw: String): String =
        if (looksLikeAsk(raw)) rewrite(raw) else raw.trim()

    private fun namedLoose(raw: String): AiApps.App? {
        val text = normalizeNames(stripLeadIns(raw))
        val lower = LoopPunct.normal(text)
        return AiApps.order.firstOrNull { lower.contains(it.name.lowercase()) }
    }

    fun normalizeNames(raw: String): String {
        var text = raw
        val askRock = Regex("""(?i)\bask\s+rock\b""")
        text = askRock.replace(text, "ask Grok")
        for ((alias, name) in aliases) {
            text = text.replace(Regex("""(?i)\b${Regex.escape(alias)}\b"""), name)
        }
        return text
    }

    fun named(raw: String): AiApps.App? {
        val text = rewrite(raw)
        val lower = LoopPunct.normal(text)
        return AiApps.order.firstOrNull { app ->
            lower.contains(app.name.lowercase())
        }
    }

    fun isAsk(raw: String): Boolean {
        val text = rewrite(raw)
        val lower = LoopPunct.normal(text)
        if (named(text) == null) return false
        return lower.startsWith("ask ") ||
            lower.startsWith("take this to ") ||
            lower.startsWith("check this with ") ||
            lower.contains(" ask ")
    }

    fun mentionsAi(raw: String): Boolean = named(raw) != null

    fun heardBack(raw: String): String = "I heard ${raw.trim().ifBlank { "nothing" }}."
}
