package uk.pixelinteractor.app.store

data class SavedItem(
    val id: String,
    val kind: String,
    val title: String,
    val url: String = "",
    val text: String = "",
    val category: String = "general",
    val notes: String = "",
    val savedAt: Long = System.currentTimeMillis()
)

data class Pinpoint(
    val id: String,
    val title: String,
    val url: String = "",
    val percent: Int = 0,
    val snippet: String = "",
    val paragraphIndex: Int = 0,
    val savedAt: Long = System.currentTimeMillis()
)

data class VoiceNote(
    val id: String,
    val day: String,
    val text: String,
    val savedAt: Long = System.currentTimeMillis()
)

data class JournalEntry(
    val day: String,
    val kind: String,
    val text: String,
    val at: Long = System.currentTimeMillis()
)

data class LinkNote(
    val title: String,
    val url: String,
    val note: String
)

data class SavedList(
    val id: String,
    val title: String,
    val links: List<LinkNote>,
    val savedAt: Long = System.currentTimeMillis()
)

data class ShortItem(
    val title: String,
    val summary: String,
    val url: String = "",
    val source: String = "local"
)

data class ResearchSession(
    val id: String,
    val discipline: String,
    val criteria: String,
    val items: List<ShortItem>,
    val index: Int = 0,
    val notes: String = "",
    val savedAt: Long = System.currentTimeMillis()
)

data class MusicTaste(
    val likes: List<String> = emptyList(),
    val dislikes: List<String> = emptyList()
)

data class UnsavedLike(
    val title: String,
    val url: String = "",
    val at: Long = System.currentTimeMillis()
)

data class Enjoyment(
    val day: String,
    val title: String,
    val liked: Boolean,
    val kind: String = "activity",
    val at: Long = System.currentTimeMillis()
)

data class AppHabit(
    val name: String,
    val count: Int = 1,
    val lastDay: String = "",
    val lastAction: String = ""
)

data class SpokenTurn(
    val day: String,
    val role: String,
    val text: String,
    val at: Long = System.currentTimeMillis()
)

data class AppEvent(
    val day: String,
    val kind: String,
    val text: String,
    val at: Long = System.currentTimeMillis()
)

data class YoutubeRef(
    val id: String,
    val title: String,
    val url: String,
    val description: String = "",
    val notes: String = "",
    val savedAt: Long = System.currentTimeMillis()
)

data class ReadingLog(
    val id: String,
    val day: String,
    val title: String,
    val url: String = "",
    val excerpt: String = "",
    val minutes: Int = 1,
    val savedAt: Long = System.currentTimeMillis()
)

data class Itinerary(
    val day: String,
    val title: String,
    val items: List<String>,
    val savedAt: Long = System.currentTimeMillis()
)

data class ExploreState(
    val topic: String = "",
    val items: List<ShortItem> = emptyList(),
    val index: Int = 0,
    val mode: String = "",
    val active: Boolean = false
)

data class SiteFeedback(
    val title: String,
    val url: String,
    val liked: Boolean,
    val note: String = "",
    val at: Long = System.currentTimeMillis()
)

data class PendingAdvice(
    val kind: String,
    val argument: String = "",
    val url: String = "",
    val title: String = ""
)

data class DayPlan(
    val day: String,
    val request: String,
    val nudge: String,
    val discipline: String,
    val criteria: String,
    val items: List<ShortItem> = emptyList(),
    val steps: List<String> = emptyList(),
    val instructions: List<String> = emptyList(),
    val instructionIndex: Int = 0,
    val raw: String = "",
    val savedAt: Long = System.currentTimeMillis()
)
