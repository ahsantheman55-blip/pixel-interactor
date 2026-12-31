package uk.pixelinteractor.app.talk

object MoveTo {
    data class Target(
        val kind: String,
        val name: String
    )

    fun parse(raw: String): Target? {
        val lower = raw.lowercase().trim()
        if (lower.startsWith("switch to ")) return null
        val prefixes = listOf("move to ", "get to ", "can you find ")
        val prefix = prefixes.firstOrNull { lower.startsWith(it) } ?: return null
        var name = raw.substring(prefix.length).trim()
        name = name.removePrefix("the ").removeSuffix(" app").removePrefix("the ").trim()
        if (name.isBlank()) return null
        if (prefix == "can you find " && name.split(" ").size > 4) return null
        if (lower.contains("bottom of") || lower.contains("get to know")) return null
        val kind = when {
            name.contains("page") || name.matches(Regex("""\d+""")) || name in setOf("next", "previous", "home") -> "page"
            name.contains("tab") -> "tab"
            else -> "app"
        }
        return Target(kind, name.replace(" tab", "").replace(" page", "").trim())
    }

    fun cleanAppName(raw: String): String =
        raw.lowercase().replace(Regex("""\b(the|app)\b"""), " ").replace(Regex("\\s+"), " ").trim()
}
