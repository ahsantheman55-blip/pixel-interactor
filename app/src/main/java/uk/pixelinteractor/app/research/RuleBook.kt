package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class RuleBook(private val file: File) {
    data class State(
        val trustedDomains: List<String> = DEFAULT_TRUSTED,
        val avoidedDomains: List<String> = emptyList(),
        val mustInclude: List<String> = emptyList(),
        val mustExclude: List<String> = emptyList()
    )

    @Volatile var state: State = load()
        private set

    fun trust(domain: String): State {
        val clean = normaliseDomain(domain)
        if (clean.isBlank()) return state
        state = state.copy(
            trustedDomains = (state.trustedDomains + clean).distinct(),
            avoidedDomains = state.avoidedDomains.filterNot { it.equals(clean, true) }
        )
        save()
        return state
    }

    fun avoid(domain: String): State {
        val clean = normaliseDomain(domain)
        if (clean.isBlank()) return state
        state = state.copy(
            avoidedDomains = (state.avoidedDomains + clean).distinct(),
            trustedDomains = state.trustedDomains.filterNot { it.equals(clean, true) }
        )
        save()
        return state
    }

    fun rememberFilters(include: List<String>, exclude: List<String>) {
        state = state.copy(
            mustInclude = (state.mustInclude + include).distinct(),
            mustExclude = (state.mustExclude + exclude).distinct()
        )
        save()
    }

    fun isTrusted(urlOrDomain: String): Boolean {
        val host = hostOf(urlOrDomain)
        return state.trustedDomains.any { trusted ->
            host == trusted || host.endsWith(".$trusted") || host.endsWith(trusted)
        }
    }

    fun isAvoided(urlOrDomain: String): Boolean {
        val host = hostOf(urlOrDomain)
        return state.avoidedDomains.any { avoided ->
            host == avoided || host.endsWith(".$avoided") || host.contains(avoided)
        }
    }

    private fun load(): State {
        if (!file.exists()) {
            val seeded = State()
            file.parentFile?.mkdirs()
            file.writeText(encode(seeded))
            return seeded
        }
        return decode(file.readText())
    }

    private fun save() {
        file.parentFile?.mkdirs()
        file.writeText(encode(state))
    }

    companion object {
        val DEFAULT_TRUSTED = listOf(
            "support.google.com",
            "wikipedia.org",
            "bbc.co.uk",
            "britannica.com",
            "plato.stanford.edu",
            "ac.uk",
            "edu"
        )

        fun encode(state: State): String {
            return JSONObject()
                .put("trustedDomains", JSONArray(state.trustedDomains))
                .put("avoidedDomains", JSONArray(state.avoidedDomains))
                .put("mustInclude", JSONArray(state.mustInclude))
                .put("mustExclude", JSONArray(state.mustExclude))
                .toString()
        }

        fun decode(raw: String): State {
            if (raw.isBlank()) return State()
            return try {
                val json = JSONObject(raw)
                State(
                    trustedDomains = json.optJSONArray("trustedDomains").strings().ifEmpty { DEFAULT_TRUSTED },
                    avoidedDomains = json.optJSONArray("avoidedDomains").strings(),
                    mustInclude = json.optJSONArray("mustInclude").strings(),
                    mustExclude = json.optJSONArray("mustExclude").strings()
                )
            } catch (_: Exception) {
                State()
            }
        }

        fun normaliseDomain(raw: String): String {
            return raw.lowercase()
                .replace("https://", "")
                .replace("http://", "")
                .substringBefore("/")
                .removePrefix("www.")
                .trim()
        }

        fun hostOf(urlOrDomain: String): String = normaliseDomain(urlOrDomain)

        private fun JSONArray?.strings(): List<String> {
            if (this == null) return emptyList()
            return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
        }
    }
}
