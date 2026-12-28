package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject

object YoutubeHandoff {
    data class State(
        val query: String = "",
        val results: List<YoutubeSearch.Hit> = emptyList(),
        val videoId: String = "",
        val title: String = "",
        val seconds: Int = 0,
        val active: Boolean = false
    )

    @Volatile var current: State = State()
        private set

    fun saveList(query: String, results: List<YoutubeSearch.Hit>) {
        current = current.copy(query = query, results = results, active = results.isNotEmpty())
    }

    fun play(hit: YoutubeSearch.Hit, seconds: Int = 0) {
        current = current.copy(videoId = hit.id, title = hit.title, seconds = seconds.coerceAtLeast(0), active = true)
    }

    fun savePosition(seconds: Int) {
        if (current.videoId.isBlank()) return
        current = current.copy(seconds = seconds.coerceAtLeast(0), active = true)
    }

    fun rewindSeconds(saved: Int = current.seconds): Int = (saved - 5).coerceAtLeast(0)

    fun resumeStart(): Int = rewindSeconds(current.seconds)

    fun encode(state: State = current): String {
        val results = JSONArray()
        state.results.forEach { hit ->
            results.put(
                JSONObject()
                    .put("id", hit.id)
                    .put("title", hit.title)
                    .put("channel", hit.channel)
                    .put("duration", hit.duration)
                    .put("views", hit.views)
            )
        }
        return JSONObject()
            .put("query", state.query)
            .put("videoId", state.videoId)
            .put("title", state.title)
            .put("seconds", state.seconds)
            .put("active", state.active)
            .put("results", results)
            .toString()
    }

    fun decode(raw: String): State {
        if (raw.isBlank()) return State()
        return try {
            val json = JSONObject(raw)
            val array = json.optJSONArray("results")
            val results = if (array == null) emptyList() else (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                YoutubeSearch.Hit(
                    item.optString("id"),
                    item.optString("title"),
                    item.optString("channel"),
                    item.optString("duration"),
                    item.optString("views")
                )
            }
            State(
                query = json.optString("query"),
                results = results,
                videoId = json.optString("videoId"),
                title = json.optString("title"),
                seconds = json.optInt("seconds"),
                active = json.optBoolean("active")
            )
        } catch (_: Exception) {
            State()
        }
    }

    fun load(raw: String) {
        current = decode(raw)
    }
}
