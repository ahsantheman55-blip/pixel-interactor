package uk.pixelinteractor.app.research

object CommandMatch {
    data class Hit(val command: String, val score: Int, val sure: Boolean)

    fun best(spoken: String, commands: List<String>): Hit? {
        val heard = norm(spoken)
        if (heard.isBlank()) return null
        val ranked = commands.map { command ->
            command to score(heard, norm(command))
        }.sortedByDescending { it.second }
        val top = ranked.firstOrNull() ?: return null
        val second = ranked.getOrNull(1)?.second ?: 0
        val sure = top.second >= 80 || (top.second >= 60 && top.second - second >= 15)
        return Hit(top.first, top.second, sure)
    }

    fun yes(raw: String): Boolean {
        val text = norm(raw)
        return text in setOf("yes", "yes please", "thats right", "that's right", "go on", "yeah", "ok", "okay")
    }

    fun no(raw: String): Boolean {
        val text = norm(raw)
        return text in setOf("no", "no thanks", "no thank you", "wrong")
    }

    fun unwrap(raw: String): String {
        var text = raw.trim()
        val lower = text.lowercase()
        when {
            lower.startsWith("watson command ") -> text = text.substring(15).trim()
            lower.startsWith("question starts ") -> {
                val rest = text.substring(16).trim()
                text = if (uk.pixelinteractor.app.talk.AskRoute.isAsk(rest) || uk.pixelinteractor.app.talk.AskRoute.named(rest) != null) rest
                else "search $rest"
            }
            lower.startsWith("next part ") -> text = text.substring(10).trim()
            lower == "send question now" -> text = "end all"
            lower == "cancel question now" -> text = "scratch that"
        }
        return text
    }

    private fun score(heard: String, command: String): Int {
        if (heard == command) return 100
        if (heard.startsWith(command) || command.startsWith(heard)) return 85
        val hw = heard.split(" ")
        val cw = command.split(" ")
        val overlap = hw.count { h -> cw.any { c -> stem(h) == stem(c) || h.startsWith(c) || c.startsWith(h) } }
        val base = if (cw.isEmpty()) 0 else (overlap * 100) / cw.size
        val distance = levenshtein(heard, command)
        val close = (100 - (distance * 100) / maxOf(heard.length, command.length, 1)).coerceAtLeast(0)
        return maxOf(base, close)
    }

    private fun stem(word: String): String = word.removeSuffix("ing").removeSuffix("ed").removeSuffix("s")

    private fun norm(raw: String): String =
        raw.lowercase().replace("'", "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
        }
        return dp[a.length][b.length]
    }
}
