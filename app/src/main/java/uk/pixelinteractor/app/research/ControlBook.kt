package uk.pixelinteractor.app.research

object ControlBook {
    data class Entry(
        val number: Int,
        val name: String,
        val kind: String,
        val key: String,
        val viewId: String,
        val label: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val destination: String = "",
        val state: String = "",
        val action: String = "",
        val used: Boolean = false,
        val relevant: Boolean = true,
        val headingLevel: Int = 0,
        val enabled: Boolean = true,
        val gone: Boolean = false
    )

    data class Listing(
        val entries: List<Entry> = emptyList(),
        val offset: Int = 0,
        val showAll: Boolean = false,
        val verbose: Boolean = false,
        val screenWidth: Int = 0,
        val screenHeight: Int = 0
    )

    fun keyOf(viewId: String, label: String, left: Int, top: Int, right: Int, bottom: Int): String =
        listOf(viewId, label, left, top, right, bottom).joinToString("|")

    fun build(raw: List<Entry>): List<Entry> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Entry>()
        raw.forEach { item ->
            if (item.name.isBlank()) return@forEach
            val dedupe = "${item.name.lowercase()}|${item.kind}|${item.viewId}|${item.left}|${item.top}"
            if (seen.add(dedupe)) out += item
        }
        return out.mapIndexed { index, item -> item.copy(number = index + 1) }
    }

    fun markUsed(entries: List<Entry>, usedKeys: Set<String>): List<Entry> =
        entries.map { it.copy(used = it.key in usedKeys) }

    fun batchPool(listing: Listing): List<Entry> {
        val pool = if (listing.showAll) listing.entries
        else listing.entries.filter { it.relevant && !it.used }.ifEmpty { listing.entries }
        return pool
    }

    fun speakBatch(listing: Listing, count: Int = 8): String {
        val slice = batchPool(listing).drop(listing.offset).take(count)
        if (slice.isEmpty()) return "There are no more controls."
        return slice.joinToString(". ") { entry ->
            if (listing.verbose) verboseLine(entry, listing.screenWidth, listing.screenHeight)
            else {
                val dest = if (entry.destination.isNotBlank()) ", ${entry.destination}" else ""
                val disabled = if (!entry.enabled) ", disabled" else ""
                val missing = if (entry.gone) ", gone" else ""
                "${entry.number}. ${entry.name}, ${entry.kind}$dest$disabled$missing"
            }
        }
    }

    fun verboseLine(entry: Entry, width: Int, height: Int): String {
        val place = PhoneNav.place(entry.left, entry.top, width.coerceAtLeast(1), height.coerceAtLeast(1))
        val state = if (entry.state.isBlank()) "" else ", ${entry.state}"
        val does = if (entry.action.isBlank()) "" else ". ${entry.action}"
        val dest = if (entry.destination.isBlank()) "" else ", ${entry.destination}"
        val disabled = if (!entry.enabled) ", disabled" else ""
        val missing = if (entry.gone) ", gone" else ""
        return "${entry.number}. ${plainName(entry.name)}, ${entry.kind}$state$disabled$missing, $place$dest$does"
    }

    fun plainName(raw: String): String {
        val id = raw.substringAfterLast('/').replace('_', ' ').replace('-', ' ').trim()
        return id.ifBlank { raw }.replace(Regex("\\s+"), " ")
    }

    fun byNumber(listing: Listing, number: Int): Entry? =
        listing.entries.firstOrNull { it.number == number }

    fun byName(listing: Listing, query: String): Entry? {
        val q = query.lowercase().trim()
        if (q.isBlank()) return null
        listing.entries.firstOrNull { it.name.equals(q, true) }?.let { return it }
        val hits = listing.entries.filter { it.name.lowercase().contains(q) }
        return hits.singleOrNull()
    }

    fun resolve(listing: Listing, spoken: String): Entry? {
        val token = spoken.trim()
        PlaylistNumber(token)?.let { return byNumber(listing, it) }
        return byName(listing, token)
    }

    fun keepNumbers(held: List<Entry>, current: List<Entry>): List<Entry> =
        held.map { item ->
            val found = refind(item, current)
            if (found == null) item.copy(gone = true)
            else item.copy(
                gone = false,
                enabled = found.enabled,
                left = found.left,
                top = found.top,
                right = found.right,
                bottom = found.bottom,
                key = found.key,
                label = found.label
            )
        }

    fun refind(held: Entry, current: List<Entry>): Entry? {
        current.firstOrNull { it.key == held.key }?.let { return it }
        current.firstOrNull {
            it.viewId.isNotBlank() && it.viewId == held.viewId && it.label.equals(held.label, true)
        }?.let { return it }
        current.firstOrNull {
            it.label.equals(held.label, true) &&
                kotlin.math.abs(it.left - held.left) < 24 &&
                kotlin.math.abs(it.top - held.top) < 24
        }?.let { return it }
        return null
    }

    fun fieldTarget(listing: Listing, spoken: String): Entry? {
        val fields = listing.copy(entries = listing.entries.filter { it.kind == "text box" || it.kind == "field" })
        if (spoken.isBlank()) return fields.entries.firstOrNull()
        return resolve(fields, spoken) ?: byName(listing, spoken)?.takeIf { it.kind == "text box" || it.kind == "field" }
    }

    private fun PlaylistNumber(raw: String): Int? =
        uk.pixelinteractor.app.scout.PlaylistName.number(raw)
}
