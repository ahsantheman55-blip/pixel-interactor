package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class PlaylistStore(private val file: File) {
    data class Item(val title: String, val url: String, val source: String)
    data class Playlist(val name: String, val items: List<Item> = emptyList())

    @Volatile private var playlists: MutableList<Playlist> = load()

    fun create(name: String): Pair<Playlist, Boolean> {
        val existing = find(name)
        if (existing != null) return existing to false
        val created = Playlist(name.trim())
        playlists += created
        save()
        return created to true
    }

    fun add(name: String, item: Item): Pair<Playlist, Boolean> {
        val (playlist, created) = create(name)
        val updated = playlist.copy(items = (playlist.items + item).distinctBy { it.url.ifBlank { it.title } })
        playlists = playlists.map { if (it.name.equals(playlist.name, true)) updated else it }.toMutableList()
        save()
        return updated to created
    }

    fun remove(name: String, url: String): Boolean {
        val playlist = find(name) ?: return false
        val kept = playlist.items.filterNot { it.url == url || it.source == url }
        if (kept.size == playlist.items.size) return false
        playlists = playlists.map { if (it.name.equals(playlist.name, true)) playlist.copy(items = kept) else it }.toMutableList()
        save()
        return true
    }

    fun spokenItems(name: String): String {
        val playlist = find(name) ?: return "I could not find a playlist called $name."
        if (playlist.items.isEmpty()) return "${playlist.name} is empty."
        return playlist.items.mapIndexed { i, item -> "${i + 1}. ${item.title}" }.joinToString(". ")
    }

    fun find(name: String): Playlist? {
        return playlists.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    }

    fun listSpoken(): String {
        if (playlists.isEmpty()) return "You have no playlists yet."
        return playlists.joinToString(". ") { "${it.name}, ${it.items.size} ${if (it.items.size == 1) "item" else "items"}" }
    }

    fun all(): List<Playlist> = playlists.toList()

    private fun load(): MutableList<Playlist> {
        if (!file.exists()) return mutableListOf()
        return try {
            val root = JSONObject(file.readText())
            val array = root.optJSONArray("playlists") ?: return mutableListOf()
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                val items = obj.optJSONArray("items")
                Playlist(
                    name = obj.optString("name"),
                    items = if (items == null) emptyList() else (0 until items.length()).map { j ->
                        val item = items.getJSONObject(j)
                        Item(item.optString("title"), item.optString("url"), item.optString("source"))
                    }
                )
            }.toMutableList()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun save() {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val items = JSONArray()
            playlist.items.forEach { item ->
                items.put(JSONObject().put("title", item.title).put("url", item.url).put("source", item.source))
            }
            array.put(JSONObject().put("name", playlist.name).put("items", items))
        }
        file.parentFile?.mkdirs()
        file.writeText(JSONObject().put("playlists", array).toString())
    }
}
