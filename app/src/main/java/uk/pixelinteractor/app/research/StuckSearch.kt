package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject

object StuckSearch {
    data class State(
        val question: String = "",
        val kind: String = "",
        val mustInclude: List<String> = emptyList(),
        val mustExclude: List<String> = emptyList(),
        val highQuality: Boolean = false,
        val place: String = "",
        val reason: String = "",
        val tried: List<String> = emptyList(),
        val active: Boolean = false
    ) {
        val saved: Boolean get() = active && question.isNotBlank()
    }

    @Volatile var current: State = State()
        private set

    fun mark(
        question: String,
        kind: String,
        filters: CurationEngine.Filters,
        place: String,
        reason: String,
        attempt: String
    ): State {
        val tried = (current.tried + attempt).distinct()
        current = State(
            question = question,
            kind = kind,
            mustInclude = filters.mustInclude,
            mustExclude = filters.mustExclude,
            highQuality = filters.highQuality,
            place = place,
            reason = reason,
            tried = tried,
            active = true
        )
        return current
    }

    fun clear() {
        current = State()
    }

    fun nextAttempt(state: State = current): String? {
        val order = when (state.kind) {
            "youtube" -> listOf("youtube-search", "web-search", "wikipedia-search")
            "wikipedia" -> listOf("wikipedia-search", "web-search", "youtube-search")
            else -> listOf("web-search", "wikipedia-search", "youtube-search")
        }
        return order.firstOrNull { it !in state.tried }
    }

    fun resumeSpoken(state: State = current): String {
        if (!state.saved) return "There is no stuck search to come back to."
        val filters = buildString {
            if (state.mustInclude.isNotEmpty()) append(" Must include ${state.mustInclude.joinToString(", ")}.")
            if (state.mustExclude.isNotEmpty()) append(" Must not include ${state.mustExclude.joinToString(", ")}.")
        }
        val tried = if (state.tried.isEmpty()) "nothing yet" else state.tried.joinToString(", ")
        return "Coming back to ${state.question}. I was at ${state.place}. It was stuck because ${state.reason}. I already tried $tried.$filters"
    }

    fun encode(state: State = current): String {
        return JSONObject()
            .put("question", state.question)
            .put("kind", state.kind)
            .put("mustInclude", JSONArray(state.mustInclude))
            .put("mustExclude", JSONArray(state.mustExclude))
            .put("highQuality", state.highQuality)
            .put("place", state.place)
            .put("reason", state.reason)
            .put("tried", JSONArray(state.tried))
            .put("active", state.active)
            .toString()
    }

    fun decode(raw: String): State {
        if (raw.isBlank()) return State()
        return try {
            val json = JSONObject(raw)
            State(
                question = json.optString("question"),
                kind = json.optString("kind"),
                mustInclude = json.optJSONArray("mustInclude").strings(),
                mustExclude = json.optJSONArray("mustExclude").strings(),
                highQuality = json.optBoolean("highQuality"),
                place = json.optString("place"),
                reason = json.optString("reason"),
                tried = json.optJSONArray("tried").strings(),
                active = json.optBoolean("active")
            )
        } catch (_: Exception) {
            State()
        }
    }

    fun load(raw: String) {
        current = decode(raw)
    }

    private fun JSONArray?.strings(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
    }
}
