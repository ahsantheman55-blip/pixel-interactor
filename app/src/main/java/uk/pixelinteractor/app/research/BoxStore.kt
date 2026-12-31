package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class BoxStore(private val file: File) {
    data class Item(
        val title: String,
        val text: String,
        val source: String,
        val topic: String,
        val why: String,
        val weight: String = "light",
        val foundAt: String = "",
        val link: String = "",
        val localPath: String = "",
        val mediaKind: String = "",
        val storage: String = ""
    )

    data class Boxes(
        val working: List<Item> = emptyList(),
        val media: List<Item> = emptyList(),
        val research: List<Item> = emptyList(),
        val contacts: List<Item> = emptyList(),
        val tradespeople: List<Item> = emptyList()
    )

    private var boxes = load()

    fun snapshot(): Boxes = boxes

    fun add(box: String, item: Item) {
        boxes = when (canonical(box)) {
            "working" -> boxes.copy(working = boxes.working + item)
            "media" -> boxes.copy(media = boxes.media + item)
            "research" -> boxes.copy(research = (boxes.research + item).sortedBy { weightRank(it.weight) })
            "contacts" -> boxes.copy(contacts = boxes.contacts + item)
            "tradespeople" -> boxes.copy(tradespeople = boxes.tradespeople + item)
            else -> boxes
        }
        save()
    }

    fun list(box: String): List<Item> = when (canonical(box)) {
        "working" -> boxes.working
        "media" -> boxes.media
        "research" -> boxes.research
        "contacts" -> boxes.contacts
        "tradespeople" -> boxes.tradespeople
        else -> emptyList()
    }

    fun moveWorking(index: Int, dest: String): Item? {
        val item = boxes.working.getOrNull(index) ?: return null
        boxes = boxes.copy(working = boxes.working.filterIndexed { i, _ -> i != index })
        add(dest, item)
        return item
    }

    fun spokenName(box: String): String = when (canonical(box)) {
        "working" -> "the working box"
        "media" -> "the media box"
        "research" -> "the research box"
        "contacts" -> "contacts"
        "tradespeople" -> "tradespeople"
        else -> box
    }

    fun canonical(raw: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("working") || lower.contains("questionable") || lower.contains("unassigned") -> "working"
            lower.contains("media") || lower.contains("audio") || lower.contains("video") -> "media"
            lower.contains("research") -> "research"
            lower.contains("contact") || lower.contains("phone") -> "contacts"
            lower.contains("trade") -> "tradespeople"
            else -> ""
        }
    }

    fun examples(): String =
        "You can say add this to the working box, put this in the media box, file this in the research box, list the media box, curate the research box, or move 2 from the working box to research."

    private fun weightRank(weight: String): Int = when (weight.lowercase()) {
        "light" -> 0
        "medium" -> 1
        else -> 2
    }

    private fun load(): Boxes {
        if (!file.exists()) return Boxes()
        return try {
            val root = JSONObject(file.readText())
            Boxes(
                working = items(root.optJSONArray("working")),
                media = items(root.optJSONArray("media")),
                research = items(root.optJSONArray("research")),
                contacts = items(root.optJSONArray("contacts")),
                tradespeople = items(root.optJSONArray("tradespeople"))
            )
        } catch (_: Exception) {
            Boxes()
        }
    }

    private fun save() {
        file.parentFile?.mkdirs()
        file.writeText(
            JSONObject()
                .put("working", array(boxes.working))
                .put("media", array(boxes.media))
                .put("research", array(boxes.research))
                .put("contacts", array(boxes.contacts))
                .put("tradespeople", array(boxes.tradespeople))
                .toString()
        )
    }

    private fun array(items: List<Item>): JSONArray {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("title", item.title)
                    .put("text", item.text)
                    .put("source", item.source)
                    .put("topic", item.topic)
                    .put("why", item.why)
                    .put("weight", item.weight)
                    .put("foundAt", item.foundAt)
                    .put("link", item.link)
                    .put("localPath", item.localPath)
                    .put("mediaKind", item.mediaKind)
                    .put("storage", item.storage)
            )
        }
        return array
    }

    private fun items(array: JSONArray?): List<Item> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            Item(
                obj.optString("title"), obj.optString("text"), obj.optString("source"),
                obj.optString("topic"), obj.optString("why"), obj.optString("weight", "light"),
                obj.optString("foundAt"),
                obj.optString("link"),
                obj.optString("localPath"),
                obj.optString("mediaKind"),
                obj.optString("storage")
            )
        }
    }

    companion object {
        fun phoneNumber(text: String): String? =
            Regex("""(?:\+44\s?\d{2,4}|\(?0\d{2,4}\)?)\s?\d{3,4}\s?\d{3,4}""").find(text)?.value
    }
}
