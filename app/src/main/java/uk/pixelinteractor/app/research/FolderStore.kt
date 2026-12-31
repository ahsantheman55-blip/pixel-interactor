package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FolderStore(private val file: File) {
    data class Item(
        val title: String,
        val link: String,
        val text: String,
        val source: String,
        val foundAt: String,
        val session: String,
        val subject: String,
        val type: String,
        val label: String,
        val pinned: Boolean = false
    )

    data class Folder(
        val name: String,
        val question: String,
        val updated: String,
        val items: List<Item> = emptyList(),
        val leads: List<String> = emptyList(),
        val seen: List<String> = emptyList(),
        val closed: Boolean = false
    )

    private var folders: MutableList<Folder> = load()
    var current: String = folders.lastOrNull { !it.closed }?.name.orEmpty()
        private set
    private var undoItem: Pair<String, Item>? = null

    fun open(name: String, question: String = ""): Folder {
        val existing = find(name)
        if (existing != null) {
            current = existing.name
            folders = folders.map { if (it.name == existing.name) it.copy(closed = false) else it }.toMutableList()
            save()
            return find(existing.name)!!
        }
        val created = Folder(name.trim().ifBlank { "research" }, question, stamp())
        folders += created
        current = created.name
        save()
        return created
    }

    fun wrap(): Folder? {
        val folder = currentFolder() ?: return null
        folders = folders.map { if (it.name == folder.name) it.copy(closed = true, updated = stamp()) else it }.toMutableList()
        current = ""
        save()
        return folder
    }

    fun currentFolder(): Folder? = folders.firstOrNull { it.name.equals(current, true) }

    fun add(item: Item, folderName: String = current): Folder {
        val folder = find(folderName) ?: open(folderName.ifBlank { "research" })
        val updated = folder.copy(
            items = (folder.items + item).distinctBy { it.link.ifBlank { it.title } },
            seen = (folder.seen + item.link + item.title).distinct(),
            updated = stamp()
        )
        replace(updated)
        return updated
    }

    fun remove(index: Int): Item? {
        val folder = currentFolder() ?: return null
        val item = folder.items.getOrNull(index) ?: return null
        undoItem = folder.name to item
        replace(folder.copy(items = folder.items.filterIndexed { i, _ -> i != index }, updated = stamp()))
        return item
    }

    fun undo(): Item? {
        val pair = undoItem ?: return null
        add(pair.second, pair.first)
        undoItem = null
        return pair.second
    }

    fun rename(name: String): Folder? {
        val folder = currentFolder() ?: return null
        val updated = folder.copy(name = name.trim(), updated = stamp())
        folders = folders.map { if (it.name == folder.name) updated else it }.toMutableList()
        current = updated.name
        save()
        return updated
    }

    fun pin(index: Int): Boolean {
        val folder = currentFolder() ?: return false
        val item = folder.items.getOrNull(index) ?: return false
        val items = folder.items.toMutableList()
        items[index] = item.copy(pinned = true)
        replace(folder.copy(items = items, updated = stamp()))
        return true
    }

    fun setLeads(leads: List<String>) {
        val folder = currentFolder() ?: return
        replace(folder.copy(leads = leads, updated = stamp()))
    }

    fun all(): List<Folder> = folders.toList()

    fun find(name: String): Folder? = folders.firstOrNull { it.name.equals(name.trim(), true) }

    fun fuzzy(words: String, whenWord: String = ""): Folder? {
        val q = tokens(words)
        if (q.isEmpty()) return folders.lastOrNull()
        return folders.maxByOrNull { folder ->
            val hay = tokens(folder.name + " " + folder.question + " " + folder.items.joinToString(" ") { it.title })
            val score = q.count { word -> hay.any { it.startsWith(word) || word.startsWith(it) } }
            val time = when {
                whenWord.contains("yesterday") && folder.updated.contains(yesterday()) -> 2
                whenWord.contains("today") && folder.updated.contains(today()) -> 2
                whenWord.contains("last week") && folder.updated >= weekAgo() -> 2
                else -> 0
            }
            score + time
        }?.takeIf { folder ->
            val hay = tokens(folder.name + " " + folder.question + " " + folder.items.joinToString(" ") { it.title })
            q.any { word -> hay.any { it.contains(word) || word.contains(it) } }
        }
    }

    fun spoken(folder: Folder): String {
        val stopped = folder.items.lastOrNull()?.title ?: "the start"
        return "${folder.name}, last worked ${folder.updated}, ${folder.items.size} items. Question: ${folder.question.ifBlank { "none saved" }}. You stopped at $stopped."
    }

    fun replaceItem(index: Int, item: Item) {
        val folder = currentFolder() ?: return
        if (index !in folder.items.indices) return
        val items = folder.items.toMutableList()
        items[index] = item
        replace(folder.copy(items = items, updated = stamp()))
    }

    fun markSeen(lead: String) {
        val folder = currentFolder() ?: return
        replace(folder.copy(seen = (folder.seen + lead).distinct(), updated = stamp()))
    }

    private fun replace(folder: Folder) {
        folders = folders.map { if (it.name.equals(folder.name, true)) folder else it }.toMutableList()
        if (folders.none { it.name.equals(folder.name, true) }) folders += folder
        save()
    }

    private fun load(): MutableList<Folder> {
        if (!file.exists()) return mutableListOf()
        return try {
            val root = JSONObject(file.readText())
            val array = root.optJSONArray("folders") ?: return mutableListOf()
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                Folder(
                    name = obj.optString("name"),
                    question = obj.optString("question"),
                    updated = obj.optString("updated"),
                    closed = obj.optBoolean("closed"),
                    leads = strings(obj.optJSONArray("leads")),
                    seen = strings(obj.optJSONArray("seen")),
                    items = items(obj.optJSONArray("items"))
                )
            }.toMutableList()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun save() {
        file.parentFile?.mkdirs()
        val array = JSONArray()
        folders.forEach { folder ->
            val items = JSONArray()
            folder.items.forEach { item ->
                items.put(
                    JSONObject()
                        .put("title", item.title)
                        .put("link", item.link)
                        .put("text", item.text)
                        .put("source", item.source)
                        .put("foundAt", item.foundAt)
                        .put("session", item.session)
                        .put("subject", item.subject)
                        .put("type", item.type)
                        .put("label", item.label)
                        .put("pinned", item.pinned)
                )
            }
            array.put(
                JSONObject()
                    .put("name", folder.name)
                    .put("question", folder.question)
                    .put("updated", folder.updated)
                    .put("closed", folder.closed)
                    .put("leads", JSONArray(folder.leads))
                    .put("seen", JSONArray(folder.seen))
                    .put("items", items)
            )
        }
        file.writeText(JSONObject().put("folders", array).toString())
    }

    private fun items(array: JSONArray?): List<Item> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            Item(
                obj.optString("title"), obj.optString("link"), obj.optString("text"), obj.optString("source"),
                obj.optString("foundAt"), obj.optString("session"), obj.optString("subject"), obj.optString("type"),
                obj.optString("label"), obj.optBoolean("pinned")
            )
        }
    }

    private fun strings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { array.optString(it) }
    }

    companion object {
        fun stamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.UK).format(Date())
        fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date())
        fun yesterday(): String = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date(System.currentTimeMillis() - 86400000L))
        fun weekAgo(): String = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date(System.currentTimeMillis() - 7 * 86400000L))
        fun tokens(raw: String): List<String> =
            raw.lowercase().replace(Regex("[^a-z0-9 ]"), " ").split(Regex("\\s+")).filter { it.length > 2 }

        fun labelOf(text: String, given: String = ""): String {
            val known = given.lowercase()
            if (known in setOf("critical", "biography", "background", "original work", "original", "other")) {
                return if (known == "original") "original work" else known
            }
            val lower = text.lowercase()
            return when {
                listOf("critique", "critic", "argues", "interpretation", "review").any { lower.contains(it) } -> "critical"
                listOf("biography", "life of", "born").any { lower.contains(it) } -> "biography"
                listOf("primary source", "original letter", "manuscript").any { lower.contains(it) } -> "original work"
                listOf("overview", "introduction", "background").any { lower.contains(it) } -> "background"
                else -> "other"
            }
        }

        fun typeOf(link: String, text: String = ""): String {
            val hay = "$link $text".lowercase()
            return when {
                hay.contains(".pdf") -> "document"
                hay.contains("youtube") || hay.contains(".mp4") -> "video"
                hay.contains(".mp3") || hay.contains("audio") || hay.contains("podcast") -> "audio"
                else -> "article"
            }
        }
    }
}
