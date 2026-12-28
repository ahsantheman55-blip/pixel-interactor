package uk.pixelinteractor.app.store

import org.json.JSONArray
import org.json.JSONObject

object StoreCodec {
    fun encode(state: StoreState): String {
        val root = JSONObject()
        root.put("items", JSONArray().also { arr -> state.items.forEach { arr.put(itemJson(it)) } })
        root.put("pinpoints", JSONArray().also { arr -> state.pinpoints.forEach { arr.put(pinJson(it)) } })
        root.put("notes", JSONArray().also { arr -> state.notes.forEach { arr.put(noteJson(it)) } })
        root.put("journal", JSONArray().also { arr -> state.journal.forEach { arr.put(journalJson(it)) } })
        root.put("lists", JSONArray().also { arr -> state.lists.forEach { arr.put(listJson(it)) } })
        root.put("turns", JSONArray().also { arr -> state.turns.forEach { arr.put(turnJson(it)) } })
        root.put("sessions", JSONArray().also { arr -> state.sessions.forEach { arr.put(sessionJson(it)) } })
        root.put("downloads", JSONArray().also { arr -> state.downloads.forEach { arr.put(itemJson(it)) } })
        root.put("trail", JSONArray(state.trail))
        root.put("rules", state.dailyRules)
        root.put("planPhrase", state.planPhrase)
        root.put("verbosity", state.verbosity)
        root.put("musicLikes", JSONArray(state.music.likes))
        root.put("musicDislikes", JSONArray(state.music.dislikes))
        root.put("unsavedTitle", state.unsavedLike?.title ?: "")
        root.put("unsavedUrl", state.unsavedLike?.url ?: "")
        root.put("lastPlace", state.lastPlace)
        root.put("lastApp", state.lastApp)
        root.put("activeSessionId", state.activeSessionId)
        root.put("readingTitle", state.readingTitle)
        root.put("readingText", state.readingText)
        root.put("readingIndex", state.readingIndex)
        root.put("acrobat", state.acrobat)
        root.put("skipGrokToday", state.skipGrokToday)
        root.put("skipGrokDay", state.skipGrokDay)
        state.dayPlan?.let { root.put("dayPlan", dayPlanJson(it)) }
        root.put("plans", JSONArray().also { arr -> state.plans.forEach { arr.put(dayPlanJson(it)) } })
        root.put("enjoyments", JSONArray().also { arr ->
            state.enjoyments.forEach {
                arr.put(JSONObject().put("day", it.day).put("title", it.title).put("liked", it.liked).put("kind", it.kind).put("at", it.at))
            }
        })
        root.put("habits", JSONArray().also { arr ->
            state.habits.forEach {
                arr.put(JSONObject().put("name", it.name).put("count", it.count).put("lastDay", it.lastDay).put("lastAction", it.lastAction))
            }
        })
        root.put("youtube", JSONArray().also { arr ->
            state.youtube.forEach {
                arr.put(JSONObject().put("id", it.id).put("title", it.title).put("url", it.url).put("description", it.description).put("notes", it.notes).put("savedAt", it.savedAt))
            }
        })
        root.put("readings", JSONArray().also { arr ->
            state.readings.forEach {
                arr.put(JSONObject().put("id", it.id).put("day", it.day).put("title", it.title).put("url", it.url).put("excerpt", it.excerpt).put("minutes", it.minutes).put("savedAt", it.savedAt))
            }
        })
        state.itinerary?.let {
            root.put("itinerary", JSONObject().put("day", it.day).put("title", it.title).put("items", JSONArray(it.items)).put("savedAt", it.savedAt))
        }
        root.put("exploreTopic", state.explore.topic)
        root.put("exploreIndex", state.explore.index)
        root.put("exploreMode", state.explore.mode)
        root.put("exploreActive", state.explore.active)
        root.put("exploreItems", JSONArray().also { arr ->
            state.explore.items.forEach {
                arr.put(JSONObject().put("title", it.title).put("summary", it.summary).put("url", it.url).put("source", it.source))
            }
        })
        root.put("stayNudge", state.stayNudge)
        root.put("offlineModelPath", state.offlineModelPath)
        root.put("studyPrompt", state.studyPrompt)
        root.put("events", JSONArray().also { arr ->
            state.events.forEach {
                arr.put(JSONObject().put("day", it.day).put("kind", it.kind).put("text", it.text).put("at", it.at))
            }
        })
        root.put("watsonMode", state.watsonMode)
        root.put("researchPaused", state.researchPaused)
        root.put("startPoint", state.startPoint)
        root.put("startPackage", state.startPackage)
        root.put("lastOpenedUrl", state.lastOpenedUrl)
        state.pending?.let {
            root.put("pending", JSONObject().put("kind", it.kind).put("argument", it.argument).put("url", it.url).put("title", it.title))
        }
        root.put("siteFeedback", JSONArray().also { arr ->
            state.siteFeedback.forEach {
                arr.put(JSONObject().put("title", it.title).put("url", it.url).put("liked", it.liked).put("note", it.note).put("at", it.at))
            }
        })
        root.put("songList", JSONArray(state.songList))
        root.put("filmList", JSONArray(state.filmList))
        root.put("internalLinks", JSONArray().also { arr ->
            state.internalLinks.forEach {
                arr.put(JSONObject().put("title", it.title).put("url", it.url).put("note", it.note))
            }
        })
        root.put("pageLinks", JSONArray().also { arr ->
            state.pageLinks.forEach {
                arr.put(JSONObject().put("title", it.title).put("url", it.url).put("note", it.note))
            }
        })
        root.put("wikiHandoff", state.wikiHandoff)
        root.put("youtubeHandoff", state.youtubeHandoff)
        root.put("stuckSearch", state.stuckSearch)
        return root.toString()
    }

    fun decode(raw: String): StoreState {
        if (raw.isBlank()) return StoreState()
        val root = JSONObject(raw)
        return StoreState(
            items = root.optJSONArray("items").mapObjects { itemFrom(it) },
            pinpoints = root.optJSONArray("pinpoints").mapObjects { pinFrom(it) },
            notes = root.optJSONArray("notes").mapObjects { noteFrom(it) },
            journal = root.optJSONArray("journal").mapObjects { journalFrom(it) },
            lists = root.optJSONArray("lists").mapObjects { listFrom(it) },
            turns = root.optJSONArray("turns").mapObjects { turnFrom(it) },
            sessions = root.optJSONArray("sessions").mapObjects { sessionFrom(it) },
            downloads = root.optJSONArray("downloads").mapObjects { itemFrom(it) },
            trail = root.optJSONArray("trail").stringList(),
            dailyRules = root.optString("rules"),
            planPhrase = root.optString("planPhrase").ifBlank { "what's the plan" },
            verbosity = root.optString("verbosity").ifBlank { "normal" },
            music = MusicTaste(
                likes = root.optJSONArray("musicLikes").stringList(),
                dislikes = root.optJSONArray("musicDislikes").stringList()
            ),
            unsavedLike = root.optString("unsavedTitle").takeIf { it.isNotBlank() }?.let {
                UnsavedLike(it, root.optString("unsavedUrl"))
            },
            lastPlace = root.optString("lastPlace"),
            lastApp = root.optString("lastApp"),
            activeSessionId = root.optString("activeSessionId"),
            readingTitle = root.optString("readingTitle"),
            readingText = root.optString("readingText"),
            readingIndex = root.optInt("readingIndex"),
            acrobat = root.optBoolean("acrobat"),
            skipGrokToday = root.optBoolean("skipGrokToday"),
            skipGrokDay = root.optString("skipGrokDay"),
            dayPlan = root.optJSONObject("dayPlan")?.let { dayPlanFrom(it) },
            plans = root.optJSONArray("plans").mapObjects { dayPlanFrom(it) },
            enjoyments = root.optJSONArray("enjoyments").mapObjects {
                Enjoyment(it.optString("day"), it.optString("title"), it.optBoolean("liked"), it.optString("kind").ifBlank { "activity" }, it.optLong("at"))
            },
            habits = root.optJSONArray("habits").mapObjects {
                AppHabit(it.optString("name"), it.optInt("count"), it.optString("lastDay"), it.optString("lastAction"))
            },
            youtube = root.optJSONArray("youtube").mapObjects {
                YoutubeRef(it.optString("id"), it.optString("title"), it.optString("url"), it.optString("description"), it.optString("notes"), it.optLong("savedAt"))
            },
            readings = root.optJSONArray("readings").mapObjects {
                ReadingLog(it.optString("id"), it.optString("day"), it.optString("title"), it.optString("url"), it.optString("excerpt"), it.optInt("minutes"), it.optLong("savedAt"))
            },
            itinerary = root.optJSONObject("itinerary")?.let {
                Itinerary(it.optString("day"), it.optString("title"), it.optJSONArray("items").stringList(), it.optLong("savedAt"))
            },
            explore = ExploreState(
                topic = root.optString("exploreTopic"),
                items = root.optJSONArray("exploreItems").mapObjects {
                    ShortItem(it.optString("title"), it.optString("summary"), it.optString("url"), it.optString("source"))
                },
                index = root.optInt("exploreIndex"),
                mode = root.optString("exploreMode"),
                active = root.optBoolean("exploreActive")
            ),
            stayNudge = root.optBoolean("stayNudge", true),
            offlineModelPath = root.optString("offlineModelPath"),
            studyPrompt = root.optString("studyPrompt").ifBlank { "What did you take from that?" },
            events = root.optJSONArray("events").mapObjects {
                AppEvent(it.optString("day"), it.optString("kind"), it.optString("text"), it.optLong("at"))
            },
            watsonMode = root.optString("watsonMode").ifBlank { "interactive" },
            researchPaused = root.optBoolean("researchPaused"),
            startPoint = root.optString("startPoint"),
            startPackage = root.optString("startPackage"),
            lastOpenedUrl = root.optString("lastOpenedUrl"),
            pending = root.optJSONObject("pending")?.let {
                PendingAdvice(it.optString("kind"), it.optString("argument"), it.optString("url"), it.optString("title"))
            },
            siteFeedback = root.optJSONArray("siteFeedback").mapObjects {
                SiteFeedback(it.optString("title"), it.optString("url"), it.optBoolean("liked"), it.optString("note"), it.optLong("at"))
            },
            songList = root.optJSONArray("songList").stringList(),
            filmList = root.optJSONArray("filmList").stringList(),
            internalLinks = root.optJSONArray("internalLinks").mapObjects {
                LinkNote(it.optString("title"), it.optString("url"), it.optString("note"))
            },
            pageLinks = root.optJSONArray("pageLinks").mapObjects {
                LinkNote(it.optString("title"), it.optString("url"), it.optString("note"))
            },
            wikiHandoff = root.optString("wikiHandoff"),
            youtubeHandoff = root.optString("youtubeHandoff"),
            stuckSearch = root.optString("stuckSearch")
        )
    }

    private fun itemJson(item: SavedItem) = JSONObject()
        .put("id", item.id).put("kind", item.kind).put("title", item.title)
        .put("url", item.url).put("text", item.text).put("category", item.category)
        .put("notes", item.notes).put("savedAt", item.savedAt)

    private fun itemFrom(o: JSONObject) = SavedItem(
        id = o.optString("id"),
        kind = o.optString("kind"),
        title = o.optString("title"),
        url = o.optString("url"),
        text = o.optString("text"),
        category = o.optString("category").ifBlank { "general" },
        notes = o.optString("notes"),
        savedAt = o.optLong("savedAt")
    )

    private fun pinJson(p: Pinpoint) = JSONObject()
        .put("id", p.id).put("title", p.title).put("url", p.url)
        .put("percent", p.percent).put("snippet", p.snippet)
        .put("paragraphIndex", p.paragraphIndex).put("savedAt", p.savedAt)

    private fun pinFrom(o: JSONObject) = Pinpoint(
        id = o.optString("id"),
        title = o.optString("title"),
        url = o.optString("url"),
        percent = o.optInt("percent"),
        snippet = o.optString("snippet"),
        paragraphIndex = o.optInt("paragraphIndex"),
        savedAt = o.optLong("savedAt")
    )

    private fun noteJson(n: VoiceNote) = JSONObject()
        .put("id", n.id).put("day", n.day).put("text", n.text).put("savedAt", n.savedAt)

    private fun noteFrom(o: JSONObject) = VoiceNote(
        id = o.optString("id"),
        day = o.optString("day"),
        text = o.optString("text"),
        savedAt = o.optLong("savedAt")
    )

    private fun journalJson(e: JournalEntry) = JSONObject()
        .put("day", e.day).put("kind", e.kind).put("text", e.text).put("at", e.at)

    private fun journalFrom(o: JSONObject) = JournalEntry(
        day = o.optString("day"),
        kind = o.optString("kind"),
        text = o.optString("text"),
        at = o.optLong("at")
    )

    private fun turnJson(turn: SpokenTurn) = JSONObject()
        .put("day", turn.day).put("role", turn.role).put("text", turn.text).put("at", turn.at)

    private fun turnFrom(o: JSONObject) = SpokenTurn(
        day = o.optString("day"),
        role = o.optString("role"),
        text = o.optString("text"),
        at = o.optLong("at")
    )

    private fun listJson(list: SavedList): JSONObject {
        val links = JSONArray()
        list.links.forEach {
            links.put(JSONObject().put("title", it.title).put("url", it.url).put("note", it.note))
        }
        return JSONObject().put("id", list.id).put("title", list.title)
            .put("links", links).put("savedAt", list.savedAt)
    }

    private fun listFrom(o: JSONObject): SavedList {
        val links = o.optJSONArray("links").mapObjects {
            LinkNote(it.optString("title"), it.optString("url"), it.optString("note"))
        }
        return SavedList(o.optString("id"), o.optString("title"), links, o.optLong("savedAt"))
    }

    private fun sessionJson(s: ResearchSession): JSONObject {
        val items = JSONArray()
        s.items.forEach {
            items.put(
                JSONObject().put("title", it.title).put("summary", it.summary)
                    .put("url", it.url).put("source", it.source)
            )
        }
        return JSONObject().put("id", s.id).put("discipline", s.discipline)
            .put("criteria", s.criteria).put("items", items).put("index", s.index)
            .put("notes", s.notes).put("savedAt", s.savedAt)
    }

    private fun sessionFrom(o: JSONObject): ResearchSession {
        val items = o.optJSONArray("items").mapObjects {
            ShortItem(it.optString("title"), it.optString("summary"), it.optString("url"), it.optString("source"))
        }
        return ResearchSession(
            id = o.optString("id"),
            discipline = o.optString("discipline"),
            criteria = o.optString("criteria"),
            items = items,
            index = o.optInt("index"),
            notes = o.optString("notes"),
            savedAt = o.optLong("savedAt")
        )
    }

    private fun dayPlanJson(plan: DayPlan): JSONObject {
        val items = JSONArray()
        plan.items.forEach {
            items.put(
                JSONObject().put("title", it.title).put("summary", it.summary)
                    .put("url", it.url).put("source", it.source)
            )
        }
        return JSONObject()
            .put("day", plan.day)
            .put("request", plan.request)
            .put("nudge", plan.nudge)
            .put("discipline", plan.discipline)
            .put("criteria", plan.criteria)
            .put("items", items)
            .put("steps", JSONArray(plan.steps))
            .put("instructions", JSONArray(plan.instructions))
            .put("instructionIndex", plan.instructionIndex)
            .put("raw", plan.raw)
            .put("savedAt", plan.savedAt)
    }

    private fun dayPlanFrom(o: JSONObject): DayPlan {
        val items = o.optJSONArray("items").mapObjects {
            ShortItem(it.optString("title"), it.optString("summary"), it.optString("url"), it.optString("source").ifBlank { "grok" })
        }
        return DayPlan(
            day = o.optString("day"),
            request = o.optString("request"),
            nudge = o.optString("nudge"),
            discipline = o.optString("discipline"),
            criteria = o.optString("criteria"),
            items = items,
            steps = o.optJSONArray("steps").stringList(),
            instructions = o.optJSONArray("instructions").stringList(),
            instructionIndex = o.optInt("instructionIndex"),
            raw = o.optString("raw"),
            savedAt = o.optLong("savedAt")
        )
    }

    private fun JSONArray?.stringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
    }

    private fun <T> JSONArray?.mapObjects(block: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i -> optJSONObject(i)?.let(block) }
    }
}

data class StoreState(
    val items: List<SavedItem> = emptyList(),
    val pinpoints: List<Pinpoint> = emptyList(),
    val notes: List<VoiceNote> = emptyList(),
    val journal: List<JournalEntry> = emptyList(),
    val lists: List<SavedList> = emptyList(),
    val turns: List<SpokenTurn> = emptyList(),
    val sessions: List<ResearchSession> = emptyList(),
    val downloads: List<SavedItem> = emptyList(),
    val trail: List<String> = emptyList(),
    val dailyRules: String = "",
    val planPhrase: String = "what's the plan",
    val verbosity: String = "normal",
    val music: MusicTaste = MusicTaste(),
    val unsavedLike: UnsavedLike? = null,
    val lastPlace: String = "",
    val lastApp: String = "",
    val activeSessionId: String = "",
    val readingTitle: String = "",
    val readingText: String = "",
    val readingIndex: Int = 0,
    val acrobat: Boolean = false,
    val skipGrokToday: Boolean = false,
    val skipGrokDay: String = "",
    val dayPlan: DayPlan? = null,
    val plans: List<DayPlan> = emptyList(),
    val enjoyments: List<Enjoyment> = emptyList(),
    val habits: List<AppHabit> = emptyList(),
    val youtube: List<YoutubeRef> = emptyList(),
    val readings: List<ReadingLog> = emptyList(),
    val itinerary: Itinerary? = null,
    val explore: ExploreState = ExploreState(),
    val stayNudge: Boolean = true,
    val offlineModelPath: String = "",
    val studyPrompt: String = "What did you take from that?",
    val events: List<AppEvent> = emptyList(),
    val watsonMode: String = "interactive",
    val researchPaused: Boolean = false,
    val startPoint: String = "",
    val startPackage: String = "",
    val lastOpenedUrl: String = "",
    val pending: PendingAdvice? = null,
    val siteFeedback: List<SiteFeedback> = emptyList(),
    val songList: List<String> = emptyList(),
    val filmList: List<String> = emptyList(),
    val internalLinks: List<LinkNote> = emptyList(),
    val pageLinks: List<LinkNote> = emptyList(),
    val wikiHandoff: String = "",
    val youtubeHandoff: String = "",
    val stuckSearch: String = ""
)
