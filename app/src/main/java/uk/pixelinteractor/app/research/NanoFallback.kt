package uk.pixelinteractor.app.research

object NanoFallback {
    data class Outcome(val text: String?, val reason: String, val usedNano: Boolean)

    fun classify(error: Throwable?): String {
        val text = generateSequence(error) { it.cause }.joinToString(" ") { it.message.orEmpty() + " " + it.javaClass.simpleName }
        val code = (error as? com.google.mlkit.genai.common.GenAiException)?.errorCode
        return when {
            code == com.google.mlkit.genai.common.GenAiException.ErrorCode.BUSY || text.contains("BUSY") -> "BUSY"
            code == com.google.mlkit.genai.common.GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED || text.contains("BACKGROUND_USE_BLOCKED") -> "BACKGROUND_USE_BLOCKED"
            code == com.google.mlkit.genai.common.GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED || text.contains("QUOTA") -> "PER_APP_BATTERY_USE_QUOTA_EXCEEDED"
            else -> "UNAVAILABLE"
        }
    }

    fun localSummary(site: String, reply: String): String {
        val latest = if (reply.length > 3000) reply.takeLast(3000) else reply
        val sentences = latest.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length > 40 }
        val take = sentences.takeLast(3).joinToString(" ").ifBlank { latest.takeLast(280) }
        return "$site takeaway: $take"
    }

    fun localCompare(summaries: Map<String, String>): String {
        if (summaries.isEmpty()) return "No AI summaries are ready to compare."
        val bits = mutableListOf("Comparison of the collected AI takeaways.")
        summaries.forEach { (site, text) -> bits += "$site: $text" }
        val words = summaries.values.flatMap { OfflineJudge.tokens(it) }
        val shared = words.groupingBy { it }.eachCount().filter { it.value >= 2 }.keys.take(6)
        if (shared.isNotEmpty()) bits += "Shared points include ${shared.joinToString(", ")}."
        bits += "I compared the short takeaways, not the raw full replies."
        return bits.joinToString(" ")
    }
}
