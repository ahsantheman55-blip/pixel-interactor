package uk.pixelinteractor.app.research

object ControlList {
    data class Control(
        val number: Int,
        val name: String,
        val kind: String,
        val destination: String = "",
        val used: Boolean = false,
        val relevant: Boolean = true
    )

    data class Listing(
        val controls: List<Control>,
        val offset: Int = 0,
        val showAll: Boolean = false
    )

    fun dedupe(items: List<Control>): List<Control> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Control>()
        items.forEach { item ->
            val key = "${item.name.lowercase()}|${item.kind}|${item.destination}"
            if (item.name.isNotBlank() && seen.add(key)) out += item
        }
        return out.mapIndexed { index, item -> item.copy(number = index + 1) }
    }

    fun fieldName(
        label: String,
        hint: String,
        description: String,
        labelledBy: String,
        nearby: String,
        viewId: String
    ): String {
        return listOf(label, hint, description, labelledBy, nearby, viewId.substringAfterLast('/').replace('_', ' '))
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && !it.equals("text box", true) }
            ?: "unnamed field"
    }

    fun rank(items: List<Control>, context: String, used: Set<Int>): List<Control> {
        val hay = context.lowercase()
        return items.map { item ->
            val relevant = when {
                hay.contains("audio") || hay.contains("player") -> item.kind in setOf("button", "slider", "control") || item.name.contains("play", true)
                hay.contains("news") -> item.kind != "menu"
                else -> item.relevant
            }
            item.copy(used = item.number in used, relevant = relevant)
        }.sortedWith(compareBy<Control> { it.used }.thenByDescending { it.relevant }.thenBy { it.number })
            .mapIndexed { index, item -> item.copy(number = index + 1) }
    }

    fun batch(listing: Listing, count: Int = 8): Pair<Listing, String> {
        val pool = if (listing.showAll) listing.controls else listing.controls.filter { it.relevant && !it.used }.ifEmpty { listing.controls }
        val slice = pool.drop(listing.offset).take(count)
        val spoken = if (slice.isEmpty()) "There are no more controls."
        else slice.joinToString(". ") { control ->
            val dest = if (control.destination.isNotBlank()) ", ${control.destination}" else ""
            "${control.number}. ${control.name}, ${control.kind}$dest"
        }
        return listing to spoken
    }

    fun nextBatch(listing: Listing): Listing = listing.copy(offset = listing.offset + 8)

    fun first(listing: Listing): Listing = listing.copy(offset = 0)

    fun byNumber(listing: Listing, number: Int): Control? = listing.controls.firstOrNull { it.number == number }

    fun confident(query: String, listing: Listing): Control? {
        val q = query.lowercase().trim()
        if (q.isBlank()) return null
        listing.controls.firstOrNull { it.name.equals(q, true) }?.let { return it }
        val hits = listing.controls.filter { it.name.lowercase().contains(q) }
        return hits.singleOrNull()
    }
}
