package uk.pixelinteractor.app.talk

object MojeekFilter {
    fun keep(title: String, url: String): Boolean {
        val host = try {
            java.net.URI(url).host.orEmpty().lowercase().removePrefix("www.")
        } catch (_: Exception) {
            ""
        }
        if (host.contains("mojeek.")) return false
        val hay = "$title $url".lowercase()
        if (hay.contains("mojeek news") || hay.contains("/news") && host.contains("mojeek")) return false
        if (title.trim().length < 4) return false
        return url.startsWith("http")
    }

    fun filter(hits: List<Pair<String, String>>): List<Pair<String, String>> =
        hits.filter { keep(it.first, it.second) }
}
