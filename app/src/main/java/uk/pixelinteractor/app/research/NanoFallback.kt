package uk.pixelinteractor.app.research

object NanoFallback {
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
