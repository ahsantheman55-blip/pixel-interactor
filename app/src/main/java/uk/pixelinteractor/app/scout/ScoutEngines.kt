package uk.pixelinteractor.app.scout

object ScoutEngines {
    val defaultOrder = listOf("Google", "Mojeek", "OpenAlex", "Brave", "DuckDuckGo", "Bing")

    data class Named(val engine: String, val topic: String)

    fun named(raw: String): Named? {
        val route = ScoutRouter.parse(raw)
        val engine = route.engine ?: return null
        val topic = listOf(route.core, route.quotes.joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ").trim()
        return Named(engine, topic)
    }

    fun order(named: String?): List<String> {
        val start = named?.takeIf { it in defaultOrder } ?: "Google"
        val rest = defaultOrder.filter { it != start }
        val ordered = if (start == "Google") listOf("Google") + rest else listOf(start, "Google") + rest.filter { it != "Google" }
        return ordered.distinct()
    }

    fun shouldFallback(rawCount: Int, failed: Boolean): Boolean = failed || rawCount <= 0

    fun stripEngine(raw: String): String {
        val hit = named(raw) ?: return raw.trim()
        return hit.topic
    }
}
