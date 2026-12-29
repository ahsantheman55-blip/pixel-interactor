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
    private val openAlexFile = File(context.filesDir, "watson-openalex-key.txt")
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

    fun openAlexKey(): String = synchronized(lock) {
        if (!openAlexFile.exists()) "" else openAlexFile.readText().trim()
    }

    fun setOpenAlexKey(value: String) = synchronized(lock) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            if (openAlexFile.exists()) openAlexFile.delete()
        } else {
            openAlexFile.writeText(trimmed)
        }
    }

    fun saveItem(kind: String, title: String, url: String, text: String, category: String, notes: String = ""): SavedItem {
        val item = SavedItem(newId(), kind, title, url, text, category.ifBlank { "general" }, notes)
        update { it.copy(items = (it.items + item).takeLast(MemoryLimits.ITEMS)) }
        return item
    }

    fun favourites(category: String? = null): List<SavedItem> {
        val all = snapshot().items.filter { it.kind == "favourite" || it.kind == "bookmark" }
        if (category.isNullOrBlank()) return all
        return all.filter { it.category.equals(category, ignoreCase = true) }
    }

    fun addNote(text: String): VoiceNote {
        val note = VoiceNote(newId(), today(), text)
        update { it.copy(notes = (it.notes + note).takeLast(MemoryLimits.NOTES)) }
        journal("note", text)
        return note
    }

    fun saveYoutube(title: String, url: String, description: String, notes: String = ""): YoutubeRef {
        val ref = YoutubeRef(newId(), title, url, description, notes)
        update { state ->
            val others = state.youtube.filterNot { it.url == url && url.isNotBlank() || it.title.equals(title, true) }
            state.copy(youtube = (others + ref).takeLast(MemoryLimits.YOUTUBE))
        }
        journal("youtube", title)
        return ref
    }

    fun saveReading(title: String, url: String, excerpt: String, minutes: Int): ReadingLog {
        val log = ReadingLog(newId(), today(), title, url, excerpt.take(2000), minutes)
        update { it.copy(readings = (it.readings + log).takeLast(MemoryLimits.READINGS)) }
        journal("reading", title)
        return log
    }

    fun saveItinerary(title: String, items: List<String>) {
        update { it.copy(itinerary = Itinerary(today(), title, items)) }
        journal("itinerary", title)
    }

    fun saveExplore(state: ExploreState) {
        update { it.copy(explore = state) }
    }

    fun alreadyRead(url: String, title: String): Boolean {
        val readings = snapshot().readings
        return readings.any { url.isNotBlank() && it.url == url || it.title.equals(title, true) }
    }

    fun addSilentNote(text: String): VoiceNote {
        val note = VoiceNote(newId(), today(), text)
        update { it.copy(notes = (it.notes + note).takeLast(MemoryLimits.NOTES)) }
        return note
    }

    fun notesFor(day: String): List<VoiceNote> = snapshot().notes.filter { it.day == day }

    fun setPending(pending: PendingAdvice?) {
        update { it.copy(pending = pending) }
    }

    fun recordFeedback(title: String, url: String, liked: Boolean, note: String) {
        val entry = SiteFeedback(title, url, liked, note)
        update { it.copy(siteFeedback = (it.siteFeedback + entry).takeLast(2000)) }
        journal(if (liked) "saved" else "note", note.ifBlank { title })
    }

    fun recordEvent(kind: String, text: String) {
        if (text.isBlank()) return
        val event = AppEvent(today(), kind, text.take(240))
        update { it.copy(events = (it.events + event).takeLast(400)) }
    }

    fun journal(kind: String, text: String) {
        if (!JournalPolicy.deliberate(kind)) return
        val entry = JournalEntry(today(), kind, text)
        update { it.copy(journal = (it.journal + entry).takeLast(MemoryLimits.JOURNAL)) }
    }

    fun journalFor(day: String): List<JournalEntry> =
        snapshot().journal.filter { it.day == day && JournalPolicy.deliberate(it.kind) }

    fun addTrail(place: String) {
        if (place.isBlank()) return
        update { it.copy(trail = (it.trail + place).takeLast(MemoryLimits.TRAIL), lastPlace = place) }
    }

    fun savePinpoint(title: String, url: String, percent: Int, snippet: String, paragraphIndex: Int): Pinpoint {
        val pin = Pinpoint(newId(), title, url, percent, snippet, paragraphIndex)
        update { it.copy(pinpoints = it.pinpoints + pin) }
        journal("pinpoint", "$title at $percent percent")
        return pin
    }

    fun saveList(title: String, links: List<LinkNote>): SavedList {
        return saveCuratedList(title, links, limit = 7)
    }

    fun saveCuratedList(title: String, links: List<LinkNote>, limit: Int = Int.MAX_VALUE): SavedList {
        val cleanTitle = title.ifBlank { "research list" }
        val list = SavedList(newId(), cleanTitle, if (limit == Int.MAX_VALUE) links else links.take(limit))
        update { state ->
            val others = state.lists.filterNot { it.title.equals(cleanTitle, ignoreCase = true) }
            state.copy(lists = (others + list).takeLast(MemoryLimits.LISTS))
        }
        journal("list", cleanTitle)
        return list
    }

    fun findList(query: String): SavedList? {
        val needle = query.lowercase()
            .replace("the ", " ")
            .replace(" list", " ")
            .replace("recall", " ")
            .replace("recalling", " ")
            .replace("saved", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val lists = snapshot().lists
        if (lists.isEmpty()) return null
        if (needle.isBlank()) return lists.last()
        lists.lastOrNull { it.title.equals(needle, ignoreCase = true) }?.let { return it }
        lists.lastOrNull { it.title.contains(needle, ignoreCase = true) }?.let { return it }
        val words = needle.split(" ").filter { it.length > 2 }
        return lists.maxByOrNull { list ->
            words.count { word -> list.title.lowercase().contains(word) || list.links.any { it.title.lowercase().contains(word) || it.note.lowercase().contains(word) } }
        }?.takeIf { list ->
            words.any { word -> list.title.lowercase().contains(word) }
        }
    }

    fun recordTurn(role: String, text: String) {
        if (text.isBlank()) return
        val turn = SpokenTurn(today(), role, text.take(500))
        update { it.copy(turns = (it.turns + turn).takeLast(MemoryLimits.TURNS)) }
    }

    fun turnsFor(day: String): List<SpokenTurn> = snapshot().turns.filter { it.day == day }

    fun saveSession(session: ResearchSession) {
        update { state ->
            val others = state.sessions.filter { it.id != session.id }
            state.copy(sessions = (others + session).takeLast(MemoryLimits.SESSIONS), activeSessionId = session.id)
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
        recordEnjoyment(title, liked = true, kind = "activity")
    }

    fun recordEnjoyment(title: String, liked: Boolean, kind: String) {
        if (title.isBlank()) return
        val entry = Enjoyment(today(), title, liked, kind)
        update { it.copy(enjoyments = (it.enjoyments + entry).takeLast(MemoryLimits.ENJOYMENTS)) }
        journal(if (liked) "enjoyed" else "not-enjoyed", title)
    }

    fun recordHabit(name: String, action: String) {
        if (name.isBlank()) return
        update { state ->
            val current = state.habits.firstOrNull { it.name == name }
            val next = if (current == null) {
                AppHabit(name, 1, today(), action)
            } else {
                current.copy(count = current.count + 1, lastDay = today(), lastAction = action)
            }
            val others = state.habits.filterNot { it.name == name }
            state.copy(habits = (others + next).sortedByDescending { it.count }.take(MemoryLimits.HABITS))
        }
    }

    fun clearLike() {
        update { it.copy(unsavedLike = null) }
    }

    fun saveDownload(title: String, text: String, url: String = "") {
        val item = SavedItem(newId(), "download", title, url, text, "downloads")
        update { it.copy(downloads = (it.downloads + item).takeLast(MemoryLimits.DOWNLOADS)) }
    }

    fun todayPlan(): DayPlan? = heldPlan()

    fun heldPlan(): DayPlan? = snapshot().dayPlan ?: snapshot().plans.lastOrNull()

    fun planFor(query: String): DayPlan? {
        val needle = query.lowercase().trim()
        val plans = snapshot().plans + listOfNotNull(snapshot().dayPlan)
        if (needle.isBlank()) return heldPlan()
        return plans.lastOrNull {
            it.discipline.contains(needle, true) ||
                it.criteria.contains(needle, true) ||
                it.request.contains(needle, true)
        } ?: heldPlan()
    }

    fun saveDayPlan(plan: DayPlan) {
        val stored = plan.copy(day = plan.day.ifBlank { today() })
        update { state ->
            val others = state.plans.filterNot {
                it.discipline.equals(stored.discipline, true) && it.criteria.equals(stored.criteria, true)
            }
            state.copy(dayPlan = stored, plans = (others + stored).takeLast(MemoryLimits.PLANS))
        }
        journal("day-plan", stored.nudge.ifBlank { stored.request })
    }

    fun daysAgo(days: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DATE, -days)
        return SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(cal.time)
    }

    fun weekDays(): List<String> = (0..6).map { daysAgo(it) }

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

object MemoryLimits {
    const val ITEMS = 5000
    const val NOTES = 4000
    const val JOURNAL = 8000
    const val LISTS = 400
    const val TURNS = 8000
    const val SESSIONS = 400
    const val PLANS = 200
    const val DOWNLOADS = 4000
    const val TRAIL = 400
    const val CURATED_LINKS = Int.MAX_VALUE
    const val ENJOYMENTS = 2000
    const val HABITS = 200
    const val YOUTUBE = 4000
    const val READINGS = 4000
}
