package uk.pixelinteractor.app.talk

import java.net.URI
import java.net.URLDecoder

object SerpLinks {
    fun unwrap(href: String): String {
        val raw = href.trim()
        if (raw.isBlank()) return raw
        return try {
            val uri = URI(raw)
            val host = uri.host.orEmpty().lowercase()
            val path = uri.path.orEmpty()
            val query = params(uri.query.orEmpty())
            query["uddg"]?.let { return decode(it) }
            if (path == "/url") {
                query["q"]?.let { return decode(it) }
                query["url"]?.let { return decode(it) }
            }
            if (path == "/goto" || path.startsWith("/goto")) {
                query["url"]?.let { return decode(it) }
                query["q"]?.let { return decode(it) }
                return raw
            }
            if (host.contains("google.") && (path == "/url" || path.startsWith("/goto"))) return raw
            raw
        } catch (_: Exception) {
            raw
        }
    }

    fun keep(title: String, href: String): Boolean {
        if (title.trim().length < 4) return false
        val url = unwrap(href)
        if (!url.startsWith("http")) return false
        val lower = url.lowercase()
        if (lower.contains("/goto")) return true
        return listOf("google.", "bing.", "duckduckgo.", "brave.com", "mojeek.com", "webcache", "accounts.google", "consent.")
            .none { lower.contains(it) }
    }

    fun openable(href: String): String {
        val url = unwrap(href)
        return if (url.startsWith("http")) url else href
    }

    private fun params(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull {
            val parts = it.split("=", limit = 2)
            if (parts.size == 2) parts[0] to decode(parts[1]) else null
        }.toMap()
    }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }
}
