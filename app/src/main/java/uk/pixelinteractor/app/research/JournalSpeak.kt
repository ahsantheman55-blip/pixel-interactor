package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.JournalEntry
import uk.pixelinteractor.app.store.StoreState

object JournalSpeak {
    fun speak(state: StoreState, day: String): String {
        val entries = state.journal.filter { it.day == day && uk.pixelinteractor.app.store.JournalPolicy.deliberate(it.kind) }
        val notes = state.notes.filter {
            it.day == day &&
                !it.text.startsWith("Guess:") &&
                !it.text.startsWith("Deeper guess") &&
                !it.text.startsWith("Reading answer:")
        }
        val useful = entries.mapNotNull { readable(it) }.distinct().takeLast(8)
        if (useful.isEmpty() && notes.isEmpty()) {
            return "Today's journal is empty so far. Say take a note if you want something kept."
        }
        val bits = mutableListOf("Today's journal.")
        if (useful.isNotEmpty()) bits += useful.joinToString(" ")
        if (notes.isNotEmpty()) bits += "Notes: ${notes.takeLast(4).joinToString(" ") { it.text }}."
        bits += "That is the journal. Say the next request."
        return bits.joinToString(" ")
    }

    private fun readable(entry: JournalEntry): String? {
        val text = entry.text.trim()
        if (text.isBlank()) return null
        if (text.length > 220) return text.take(220)
        return text
    }
}
