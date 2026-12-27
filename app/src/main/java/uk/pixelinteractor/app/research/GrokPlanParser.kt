package uk.pixelinteractor.app.research

import org.json.JSONObject
import uk.pixelinteractor.app.store.DayPlan
import uk.pixelinteractor.app.store.ShortItem

object GrokPlanParser {
    fun parse(raw: String, request: String, day: String): DayPlan {
        val jsonText = extractJson(raw)
        if (jsonText != null) {
            try {
                val root = JSONObject(jsonText)
                val items = mutableListOf<ShortItem>()
                val array = root.optJSONArray("items")
                if (array != null) {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val title = item.optString("title").trim()
                        if (title.isBlank()) continue
                        items += ShortItem(
                            title = title,
                            summary = item.optString("summary").ifBlank { item.optString("note") }.trim(),
                            url = item.optString("url").trim(),
                            source = "grok"
                        )
                    }
                }
                return DayPlan(
                    day = day,
                    request = request,
                    nudge = root.optString("nudge").ifBlank { root.optString("reasoning") }.trim()
                        .ifBlank { raw.take(240) },
                    discipline = root.optString("discipline").ifBlank { request }.trim(),
                    criteria = root.optString("criteria").ifBlank { request }.trim(),
                    items = items.take(10),
                    steps = stringList(root, "steps"),
                    instructions = stringList(root, "instructions").ifEmpty { stringList(root, "watson_instructions") },
                    raw = raw
                )
            } catch (_: Exception) {
                // Fall through to a prose reading of the same reply.
            }
        }
        return fromProse(raw, request, day)
    }

    fun extractJson(raw: String): String? {
        val fenced = Regex("```(?:json)?\\s*(\\{.*?\\})\\s*```", RegexOption.DOT_MATCHES_ALL).find(raw)
        if (fenced != null) return fenced.groupValues[1]
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start >= 0 && end > start) return raw.substring(start, end + 1)
        return null
    }

    private fun fromProse(raw: String, request: String, day: String): DayPlan {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        val items = lines.mapNotNull { line ->
            val cleaned = line.replace(Regex("^\\d+[.)]\\s*"), "")
            if (cleaned.length < 8) return@mapNotNull null
            val url = Regex("""https?://\S+""").find(cleaned)?.value.orEmpty()
            val title = cleaned.substringBefore(".").substringBefore(" - ").take(80)
            ShortItem(title, cleaned.take(180), url, "grok")
        }.take(8)
        val nudge = lines.firstOrNull()?.take(240) ?: raw.take(240)
        return DayPlan(
            day = day,
            request = request,
            nudge = nudge,
            discipline = request,
            criteria = request,
            items = items,
            steps = lines.drop(1).take(6),
            instructions = emptyList(),
            raw = raw
        )
    }

    private fun stringList(root: JSONObject, key: String): List<String> {
        val array = root.optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).map { array.optString(it).trim() }.filter { it.isNotBlank() }
    }
}
