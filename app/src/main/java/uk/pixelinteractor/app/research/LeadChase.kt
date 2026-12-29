package uk.pixelinteractor.app.research

object LeadChase {
    private val stop = setOf(
        "this", "that", "with", "from", "have", "were", "been", "their", "there", "about", "which",
        "would", "could", "should", "into", "than", "then", "them", "they", "what", "when", "your"
    )

    fun keywords(text: String, limit: Int = 8): List<String> {
        return text.lowercase().replace(Regex("[^a-z0-9 ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length > 4 && it !in stop }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
            .take(limit)
    }

    fun similarity(query: String, candidate: String): Int {
        val a = keywords(query, 12).toSet()
        val b = keywords(candidate, 12).toSet()
        if (a.isEmpty() || b.isEmpty()) return 0
        return a.intersect(b).size * 10 + a.count { word -> b.any { it.startsWith(word.take(4)) } }
    }

    fun rank(query: String, candidates: List<Pair<String, String>>, held: Set<String>): List<Pair<String, String>> {
        return candidates
            .filter { (title, url) -> title.lowercase() !in held && url.lowercase() !in held }
            .filter { (title, url) -> similarity(query, "$title $url") >= 10 }
            .sortedByDescending { (title, url) -> similarity(query, "$title $url") }
    }

    fun nextLead(leads: List<String>, seen: Set<String>): String? =
        leads.firstOrNull { it.lowercase() !in seen }

    fun remaining(leads: List<String>, seen: Set<String>): List<String> =
        leads.filter { it.lowercase() !in seen }
}
