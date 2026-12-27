package uk.pixelinteractor.app.store

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class WatsonStore(context: Context) {
    private val file = File(context.filesDir, "watson-store.json")
    private val keyFile = File(context.filesDir, "watson-grok-key.txt")
    private val lock = Any()

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date())

    fun yesterday(): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DATE, -1)
        return SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(cal.time)
    }

    fun snapshot(): StoreState = synchronized(lock) { read() }

    fun update(block: (StoreState) -> StoreState): StoreState = synchronized(lock) {
        val next = block(read())
        write(next)
        next
    }

    fun grokKey(): String = synchronized(lock) {
        if (!keyFile.exists()) "" else keyFile.readText().trim()
    }

    fun setGrokKey(value: String) = synchronized(lock) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            if (keyFile.exists()) keyFile.delete()
        } else {
            keyFile.writeText(trimmed)
        }
    }

    fun hasGrokKey(): Boolean = grokKey().isNotBlank()

    fun saveItem(kind: String, title: String, url: String, text: String, category: String, notes: String = ""): SavedItem {
        val item = SavedItem(newId(), kind, title, url, text, category.ifBlank { "general" }, notes)
        update { it.copy(items = it.items + item) }
        return item
    }

    fun favourites(category: String? = null): List<SavedItem> {
        val all = snapshot().items.filter { it.kind == "favourite" || it.kind == "bookmark" }
        if (category.isNullOrBlank()) return all
        return all.filter { it.category.equals(category, ignoreCase = true) }
    }

    fun addNote(text: String): VoiceNote {
        val note = VoiceNote(newId(), today(), text)
        update { it.copy(notes = it.notes + note) }
        journal("note", text)
        return note
    }

    fun notesFor(day: String): List<VoiceNote> = snapshot().notes.filter { it.day == day }

    fun journal(kind: String, text: String) {
        val entry = JournalEntry(today(), kind, text)
        update { it.copy(journal = (it.journal + entry).takeLast(400)) }
    }

    fun journalFor(day: String): List<JournalEntry> = snapshot().journal.filter { it.day == day }

    fun addTrail(place: String) {
        if (place.isBlank()) return
        update { it.copy(trail = (it.trail + place).takeLast(40), lastPlace = place) }
    }

    fun savePinpoint(title: String, url: String, percent: Int, snippet: String, paragraphIndex: Int): Pinpoint {
        val pin = Pinpoint(newId(), title, url, percent, snippet, paragraphIndex)
        update { it.copy(pinpoints = it.pinpoints + pin) }
        journal("pinpoint", "$title at $percent percent")
        return pin
    }

    fun saveList(title: String, links: List<LinkNote>): SavedList {
        val list = SavedList(newId(), title, links.take(7))
        update { it.copy(lists = it.lists + list) }
        journal("list", title)
        return list
    }

    fun saveSession(session: ResearchSession) {
        update { state ->
            val others = state.sessions.filter { it.id != session.id }
            state.copy(sessions = others + session, activeSessionId = session.id)
        }
    }

    fun activeSession(): ResearchSession? {
        val state = snapshot()
        return state.sessions.firstOrNull { it.id == state.activeSessionId } ?: state.sessions.lastOrNull()
    }

    fun sessionFor(discipline: String): ResearchSession? {
        return snapshot().sessions.lastOrNull { it.discipline.contains(discipline, ignoreCase = true) }
    }

    fun markLike(title: String, url: String) {
        update { it.copy(unsavedLike = UnsavedLike(title, url)) }
    }

    fun clearLike() {
        update { it.copy(unsavedLike = null) }
    }

    fun saveDownload(title: String, text: String, url: String = "") {
        val item = SavedItem(newId(), "download", title, url, text, "downloads")
        update { it.copy(downloads = (it.downloads + item).takeLast(30)) }
    }

    fun todayPlan(): DayPlan? {
        val plan = snapshot().dayPlan ?: return null
        return plan.takeIf { it.day == today() }
    }

    fun saveDayPlan(plan: DayPlan) {
        update { it.copy(dayPlan = plan.copy(day = today())) }
        journal("day-plan", plan.nudge.ifBlank { plan.request })
    }

    fun skipGrokToday(): Boolean {
        val state = snapshot()
        return state.skipGrokToday && state.skipGrokDay == today()
    }

    fun setSkipGrokToday(skip: Boolean) {
        update { it.copy(skipGrokToday = skip, skipGrokDay = if (skip) today() else "") }
    }

    private fun read(): StoreState {
        if (!file.exists()) return StoreState()
        return try {
            StoreCodec.decode(file.readText())
        } catch (_: Exception) {
            StoreState()
        }
    }

    private fun write(state: StoreState) {
        file.writeText(StoreCodec.encode(state))
    }

    private fun newId(): String = UUID.randomUUID().toString()
}
