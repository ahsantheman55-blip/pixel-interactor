package uk.pixelinteractor.app.nav

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import uk.pixelinteractor.app.a11y.WatsonAccessibilityService
import uk.pixelinteractor.app.music.MusicRecommender
import uk.pixelinteractor.app.net.NetworkCheck
import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.research.DayRecall
import uk.pixelinteractor.app.research.GrokClient
import uk.pixelinteractor.app.research.GrokGate
import uk.pixelinteractor.app.research.HabitGuess
import uk.pixelinteractor.app.research.OffTopic
import uk.pixelinteractor.app.research.OfflineJudge
import uk.pixelinteractor.app.research.OfflineMind
import uk.pixelinteractor.app.research.OfflineReasoner
import uk.pixelinteractor.app.research.RequestTier
import uk.pixelinteractor.app.research.ResearchPhrases
import uk.pixelinteractor.app.store.DayPlan
import uk.pixelinteractor.app.store.PendingAdvice
import uk.pixelinteractor.app.youtube.YouTubeLinks
import uk.pixelinteractor.app.speech.BritishTts
import uk.pixelinteractor.app.store.LinkNote
import uk.pixelinteractor.app.store.ResearchSession
import uk.pixelinteractor.app.store.ShortItem
import uk.pixelinteractor.app.store.WatsonStore
import uk.pixelinteractor.app.trouble.KnownIssues
import uk.pixelinteractor.app.trouble.OcrReader
import java.util.UUID

class PhaseTwo(
    private val context: Context,
    private val store: WatsonStore,
    private val tts: BritishTts,
    private val say: (String) -> Unit,
    private val sandbox: () -> Boolean,
    private val showShortlist: (List<ShortItem>, Boolean) -> Unit,
    private val openUrl: (String, String) -> Unit,
    private val sayMore: (String) -> Unit = say
) {
    private var handsFree = false
    private var handsFreePaused = false
    private var briefText: String = ""
    private val fetchedPages = mutableListOf<String>()
    private val multiAi = uk.pixelinteractor.app.research.MultiAiLoop()
    private val main = Handler(Looper.getMainLooper())
    var noteCapture: Boolean = false
        private set
    var rulesCapture: Boolean = false
        private set
    private var pendingList = mutableListOf<LinkNote>()
    private var lastTrouble: String = ""
    private var remindedUnsaved: Boolean = false
    private var chessActive: Boolean = false
    private var chessGames: List<uk.pixelinteractor.app.chess.PgnGame> = emptyList()
    private var chessIndex: Int = 0
    private var chessMove: Int = 0
    private var chessBoard = uk.pixelinteractor.app.chess.ChessBoard()
    private var chessRecorded = uk.pixelinteractor.app.chess.ChessBoard()
    private var awaitingStudyTopic: Boolean = false
    private var awaitingPrompt: Boolean = false
    private var loopStage: String = ""
    private var loopLane: String = ""
    private var loopCategory: String = ""
    private var loopItems: List<ShortItem> = emptyList()
    private val loopApps = mutableListOf<String>()
    private var chimePosted: Boolean = false
    private var collectedItems: List<ShortItem> = emptyList()
    private val keptItems = mutableSetOf<Int>()
    private val pageOffsets = mutableMapOf("websites" to 0, "audio" to 0, "video" to 0)
    private var waitingForNextAi: Boolean = false
    private val conversation = mutableListOf<Pair<String, String>>()
    private var awaitingWikiTopic: Boolean = false
    private var awaitingSearchTopic: Boolean = false
    private var awaitingYoutubeTopic: Boolean = false
    private var wikiCandidates: List<uk.pixelinteractor.app.research.WikipediaReader.Candidate> = emptyList()
    private var lastPickIndex: Int = 0
    private val wikiBook = uk.pixelinteractor.app.research.WikiBook(java.io.File(context.filesDir, "watson_book.md"))
    private val ruleBook = uk.pixelinteractor.app.research.RuleBook(java.io.File(context.filesDir, "watson_rules.json"))
    private val playlists = uk.pixelinteractor.app.research.PlaylistStore(java.io.File(context.filesDir, "watson_playlists.json"))
    private var activeListKind: String = ""
    private var webHits: List<uk.pixelinteractor.app.research.WebSearch.Hit> = emptyList()
    private var refHits: List<uk.pixelinteractor.app.research.WikipediaReader.Candidate> = emptyList()
    private var lastFullItems: List<uk.pixelinteractor.app.research.CurationEngine.Item> = emptyList()
    private var lastFilters = uk.pixelinteractor.app.research.CurationEngine.Filters("")
    private var currentPageTitle: String = ""
    private var currentPageUrl: String = ""
    private var currentPageText: String = ""
    private var playlistQueue: List<uk.pixelinteractor.app.research.PlaylistStore.Item> = emptyList()

    fun trackOpenApp(pkg: String) {
        if (pkg.isBlank() || pkg == context.packageName) return
        if (loopStage.isNotBlank() && pkg !in loopApps) loopApps += pkg
    }

    fun handleCombined(raw: String, service: WatsonAccessibilityService?): Boolean {
        val parts = CombinedAsk.parse(raw) ?: return false
        if (parts.note) saveNoteHere(parts.topic, service, speakNow = false)
        if (parts.plan) {
            store.saveDayPlan(DayPlan(store.today(), parts.topic, "Plan for ${parts.topic}.", disciplineOf(parts.topic), parts.topic))
        }
        if (parts.music) {
            startMusicLoop(parts.topic.ifBlank { raw }, service)
            return true
        }
        if (parts.deep || parts.light || parts.curation || parts.plan) {
            startResearch(parts.topic.ifBlank { raw }, raw)
            return true
        }
        if (parts.note) {
            say("Note saved here, against ${currentPlace(service)}.")
            return true
        }
        return false
    }

    fun intercept(command: ParsedCommand, raw: String, service: WatsonAccessibilityService?): Boolean {
        val text = raw.ifBlank { command.argument }
        if (command.kind == ParsedCommand.Kind.MULTI_AI_CONFIG) {
            multiAi.configure(text)
            say(uk.pixelinteractor.app.research.AiShortlist.spoken(multiAi.sites))
            return true
        }
        if (command.kind == ParsedCommand.Kind.MULTI_AI_START) {
            startMultiAi(command.argument.ifBlank { text })
            return true
        }
        if (multiAi.stage != uk.pixelinteractor.app.research.MultiAiLoop.Stage.IDLE &&
            text.lowercase().contains("open in chrome")
        ) {
            uk.pixelinteractor.app.WatsonSession.forceChrome = true
            uk.pixelinteractor.app.WatsonSession.hideEmbedded?.invoke()
            fallbackAiToChrome(multiAi.current()?.url.orEmpty())
            return true
        }
        if (multiAi.stage != uk.pixelinteractor.app.research.MultiAiLoop.Stage.IDLE && handleMultiAi(command, text, service)) {
            return true
        }
        if (command.kind == ParsedCommand.Kind.STOP_SPEAKING || text.equals("stop", true) ||
            text.equals("stop reading", true)
        ) {
            tts.stop()
            say("Stopped.")
            return true
        }
        restoreWikiHandoff()
        restoreYoutubeHandoff()
        restoreStuckSearch()
        if (text.equals("come back", true) || text.equals("come back to it", true)) {
            resumeStuckSearch()
            return true
        }
        if (command.kind == ParsedCommand.Kind.GO_TO_SLEEP) {
            awaitingWikiTopic = false
            awaitingSearchTopic = false
            awaitingYoutubeTopic = false
        }
        if ((awaitingWikiTopic || awaitingSearchTopic || awaitingYoutubeTopic) && text.isNotBlank() &&
            command.kind != ParsedCommand.Kind.GO_TO_SLEEP &&
            command.kind != ParsedCommand.Kind.STOP_SPEAKING
        ) {
            val waitingWiki = awaitingWikiTopic
            val waitingYoutube = awaitingYoutubeTopic
            val preview = HeardEntry.route(
                text,
                HeardRoute.State(
                    listActive = listIsActive(),
                    listSize = listSize(),
                    awaitingTopic = awaitingSearchTopic || awaitingWikiTopic,
                    awaitingYoutube = awaitingYoutubeTopic
                )
            )
            if (preview.action != HeardRoute.Action.CONTROL) {
                awaitingWikiTopic = false
                awaitingSearchTopic = false
                awaitingYoutubeTopic = false
                if (waitingYoutube) searchYoutubeList(text)
                else if (waitingWiki && preview.action != HeardRoute.Action.WIKI_HOME) startWikipedia(text)
                else applyHeardRoute(text)
                return true
            }
            awaitingWikiTopic = false
            awaitingSearchTopic = false
            awaitingYoutubeTopic = false
        }
        if (handleBookCommand(text)) return true
        if (handleRuleCommand(text)) return true
        if (handlePlaylistCommand(text)) return true
        if (handleCurationFollowUp(text)) return true
        if (handleSourcesCommand(text)) return true
        if (handleResultPick(text)) return true
        if (youtubeLectureRequest(text) ||
            text.lowercase().startsWith("find ") && text.lowercase().contains(" on youtube")
        ) {
            searchYoutubeList(text)
            return true
        }
        if (returnYoutubeRequest(text)) {
            resumeYoutube()
            return true
        }
        if (command.kind == ParsedCommand.Kind.RETURN_ARTICLE || returnArticleRequest(text)) {
            returnToArticle()
            return true
        }
        if ((command.kind == ParsedCommand.Kind.READ_MORE || readMoreRequest(text)) &&
            uk.pixelinteractor.app.research.SessionHandoff.current.active
        ) {
            readMoreArticle()
            return true
        }
        if (text.equals("previous section", true) &&
            uk.pixelinteractor.app.research.SessionHandoff.current.active
        ) {
            previousArticleSection()
            return true
        }
        if (command.kind == ParsedCommand.Kind.OPEN_SITE ||
            uk.pixelinteractor.app.research.NamedSites.match(text) != null
        ) {
            openNamedSite(text)
            return true
        }
        if (handleCollectedList(text)) return true
        if (command.kind == ParsedCommand.Kind.READ_SCREEN ||
            uk.pixelinteractor.app.reading.HandsFreeReading.wantsScreenRead(text)
        ) {
            readScreenAloud(service)
            return true
        }
        if (handsFree && handleHandsFree(text, service)) return true
        if (handleCombined(text, service)) return true
        if (command.kind == ParsedCommand.Kind.LOOP_DONE) {
            sealLoop("You said done.")
            return true
        }
        if (loopStage.isNotBlank() && command.kind != ParsedCommand.Kind.GO_TO_SLEEP &&
            command.kind != ParsedCommand.Kind.CONTINUOUS_MODE && command.kind != ParsedCommand.Kind.INTERACTIVE_MODE
        ) {
            if (handleLoopSpeech(text, service)) return true
        }
        if (command.kind == ParsedCommand.Kind.CONTINUOUS_MODE || command.kind == ParsedCommand.Kind.INTERACTIVE_MODE ||
            command.kind == ParsedCommand.Kind.SMALL_BREAK || command.kind == ParsedCommand.Kind.RESUME_AFTER_BREAK ||
            command.kind == ParsedCommand.Kind.SITE_FEEDBACK || command.kind == ParsedCommand.Kind.READ_LINK_LIST ||
            command.kind == ParsedCommand.Kind.FILM_LIST || command.kind == ParsedCommand.Kind.SONG_LIST ||
            command.kind == ParsedCommand.Kind.ADD_SONG || command.kind == ParsedCommand.Kind.ADD_FILM ||
            command.kind == ParsedCommand.Kind.SOURCE_DIRECTORY || command.kind == ParsedCommand.Kind.DOCUMENT_MAP ||
            command.kind == ParsedCommand.Kind.SKIP_SECTION || command.kind == ParsedCommand.Kind.CHESS_DIAGRAM
        ) {
            return handle(command, raw, service)
        }
        val pending = store.snapshot().pending
        if (pending != null && pending.kind == "research-brief" &&
            uk.pixelinteractor.app.reading.HandsFreeReading.wantsRead(text)
        ) {
            store.setPending(null)
            val session = store.activeSession()
            if (session != null) openAndReadFirst(session.items, pending.argument)
            else say("I have no research source ready to read.")
            return true
        }
        if (pending != null && (command.kind == ParsedCommand.Kind.YES || command.kind == ParsedCommand.Kind.CONFIRM_ADVICE ||
                text.lowercase().contains("open it") || text.lowercase() == "continue")
        ) {
            executePending(pending, service)
            return true
        }
        if (pending != null && command.kind == ParsedCommand.Kind.NO) {
            store.setPending(null)
            say("Staying here. I will not act until you ask again.")
            return true
        }
        if (ModeGate.isContinuous(store.snapshot().watsonMode) && ModeGate.acting(command.kind)) {
            say("This is continuous mode. I am listening, not acting. Say interactive mode if you want me to act.")
            return true
        }
        if (store.snapshot().researchPaused && command.kind == ParsedCommand.Kind.RESEARCH) {
            say("Research is paused for your break. Say resume research when you want to return.")
            return true
        }
        if (applyHeardRoute(text)) return true
        if (!ModeGate.isContinuous(store.snapshot().watsonMode) && needsAdvice(command.kind)) {
            adviseThenWait(command, raw, service)
            return true
        }
        return false
    }

    fun handle(command: ParsedCommand, raw: String, service: WatsonAccessibilityService?): Boolean {
        if (awaitingStudyTopic) {
            awaitingStudyTopic = false
            startStudy(raw)
            return true
        }
        if (awaitingPrompt) {
            awaitingPrompt = false
            say("Thank you. Say next one to continue.")
            return true
        }
        if (noteCapture) {
            if (command.kind == ParsedCommand.Kind.STOP_DICTATING || command.kind == ParsedCommand.Kind.GO_TO_SLEEP) {
                noteCapture = false
                say("Note saved.")
            } else {
                val spoken = raw.ifBlank { command.argument }
                if (store.snapshot().startPoint.isNotBlank() && noteCapture) {
                    saveNoteHere(spoken, service, speakNow = false)
                    say("Noted here, against ${currentPlace(service)}. Continue, or say stop dictating.")
                } else {
                    store.addNote(spoken)
                    say("Noted. Continue, or say stop dictating.")
                }
            }
            return true
        }
        if (rulesCapture) {
            store.update { it.copy(dailyRules = raw.ifBlank { command.argument }) }
            rulesCapture = false
            store.journal("rules", store.snapshot().dailyRules)
            say("Today's rules are saved.")
            return true
        }
        return when (command.kind) {
            ParsedCommand.Kind.ACROBAT -> {
                store.update { it.copy(acrobat = true) }
                store.recordEvent("setting", "acrobat mode on")
                say("Acrobat mode. TalkBack can stay on. I will move focus in long jumps, high jumps, backwards moves, and somersaults. I will not take over touch, and I will not switch TalkBack off.")
                true
            }
            ParsedCommand.Kind.ACROBAT_JUMP -> {
                if (service == null) say(needService())
                else say(service.acrobatJump(command.argument, sandbox()))
                true
            }
            ParsedCommand.Kind.SAVE_FAVOURITE, ParsedCommand.Kind.BOOKMARK_CATEGORY -> {
                saveCurrent(service, command.argument.ifBlank { "general" }, favourite = true)
                true
            }
            ParsedCommand.Kind.LIST_FAVOURITES -> {
                val items = store.favourites(command.argument.ifBlank { null })
                if (items.isEmpty()) say("No favourites in that category yet.")
                else say(items.take(8).joinToString(" ") { "${it.title}, ${it.category}." })
                true
            }
            ParsedCommand.Kind.OPEN_FAVOURITE -> {
                val hit = store.favourites().firstOrNull { it.title.contains(command.argument, true) }
                if (hit == null) say("I cannot find that favourite.")
                else if (hit.url.isNotBlank()) openUrl(hit.url, "Opening ${hit.title}.")
                else say(hit.text.ifBlank { hit.title })
                true
            }
            ParsedCommand.Kind.SAVE_PAGE -> {
                saveCurrent(service, "later reading", favourite = false)
                true
            }
            ParsedCommand.Kind.SAVE_POSITION -> {
                savePosition(service)
                true
            }
            ParsedCommand.Kind.RETURN_POSITION -> {
                returnPosition(service)
                true
            }
            ParsedCommand.Kind.APP_TROUBLE -> {
                appTrouble(service)
                true
            }
            ParsedCommand.Kind.MUSIC_RECOMMEND -> {
                val pieces = MusicRecommender.recommend(command.argument.ifBlank { raw }, store.snapshot().music)
                say("Starter music list, which you can teach. ${MusicRecommender.spoken(pieces)} Say I like, then a mood or composer, or search YouTube for the title. I cannot read YouTube history.")
                store.journal("music", pieces.joinToString { it.title })
                true
            }
            ParsedCommand.Kind.MUSIC_LIKE -> {
                val next = MusicRecommender.teachLike(store.snapshot().music, command.argument)
                store.update { it.copy(music = next) }
                say("I will lean toward ${command.argument} next time.")
                true
            }
            ParsedCommand.Kind.MUSIC_DISLIKE -> {
                val next = MusicRecommender.teachDislike(store.snapshot().music, command.argument)
                store.update { it.copy(music = next) }
                say("I will avoid ${command.argument} next time.")
                true
            }
            ParsedCommand.Kind.SAVE_LIST -> {
                saveSeven(service)
                true
            }
            ParsedCommand.Kind.READ_LISTS -> {
                val lists = store.snapshot().lists
                if (lists.isEmpty()) say("No saved lists yet.")
                else say(lists.takeLast(8).joinToString(" ") { list ->
                    "${list.title}: ${list.links.joinToString("; ") { it.title }}."
                })
                true
            }
            ParsedCommand.Kind.RECALL_LIST -> {
                recallList(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.RECALL_DAY -> {
                say(DayRecall.context(store.snapshot(), store.today()))
                true
            }
            ParsedCommand.Kind.RECALL_WEEK -> {
                val day = if ((command.argument.ifBlank { raw }).contains("yesterday")) store.yesterday() else store.today()
                if ((command.argument.ifBlank { raw }).contains("yesterday") && !(command.argument.ifBlank { raw }).contains("week")) {
                    say(DayRecall.context(store.snapshot(), day))
                } else {
                    say(DayRecall.week(store.snapshot(), store.weekDays()))
                }
                true
            }
            ParsedCommand.Kind.RECALL_PROJECT -> {
                say(DayRecall.project(store.snapshot(), command.argument.ifBlank { raw }))
                true
            }
            ParsedCommand.Kind.TAKE_NOTE -> {
                if (command.argument == "here" || command.argument.startsWith("here ")) {
                    val body = command.argument.removePrefix("here").trim()
                    if (body.isBlank()) {
                        noteCapture = true
                        store.update { it.copy(startPoint = currentPlace(service)) }
                        say("Taking a note here, against ${currentPlace(service)}. Speak, then say stop dictating.")
                    } else {
                        saveNoteHere(body, service, speakNow = true)
                    }
                } else if (command.argument.isNotBlank()) {
                    store.addNote(command.argument)
                    say("Note saved.")
                } else {
                    noteCapture = true
                    say("Taking a note. Speak, then say stop dictating.")
                }
                true
            }
            ParsedCommand.Kind.MAKE_PLAN, ParsedCommand.Kind.LIGHT_RESEARCH -> {
                startResearch(command.argument.ifBlank { raw }, raw)
                true
            }
            ParsedCommand.Kind.LOOP_DONE -> {
                sealLoop("You said done.")
                true
            }
            ParsedCommand.Kind.READ_SCREEN -> {
                readScreenAloud(service)
                true
            }
            ParsedCommand.Kind.NEXT_SOURCE -> {
                handleHandsFree("next source", service)
                true
            }
            ParsedCommand.Kind.PAUSE_READING -> {
                handleHandsFree("pause", service)
                true
            }
            ParsedCommand.Kind.READ_MORE -> {
                if (uk.pixelinteractor.app.research.SessionHandoff.current.active) readMoreArticle()
                else handleHandsFree("keep reading", service)
                true
            }
            ParsedCommand.Kind.WIKI_LOOKUP -> {
                startWikipedia(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.YOUTUBE_LECTURE -> {
                searchYoutubeList(command.argument)
                true
            }
            ParsedCommand.Kind.RETURN_ARTICLE -> {
                returnToArticle()
                true
            }
            ParsedCommand.Kind.MULTI_AI_START -> {
                startMultiAi(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.MULTI_AI_CONFIG -> {
                multiAi.configure(command.argument.ifBlank { raw })
                say(uk.pixelinteractor.app.research.AiShortlist.spoken(multiAi.sites))
                true
            }
            ParsedCommand.Kind.MULTI_AI_CAPTURE, ParsedCommand.Kind.MULTI_AI_COMPARE,
            ParsedCommand.Kind.MULTI_AI_SHUFFLE, ParsedCommand.Kind.MULTI_AI_WHAT -> {
                handleMultiAi(command, raw, service)
                true
            }
            ParsedCommand.Kind.READ_NOTES -> {
                speakNotes(store.today(), "today")
                true
            }
            ParsedCommand.Kind.YESTERDAY_NOTES -> {
                speakNotes(store.yesterday(), "yesterday")
                true
            }
            ParsedCommand.Kind.DAY_JOURNAL -> {
                say(uk.pixelinteractor.app.research.JournalSpeak.speak(store.snapshot(), store.today()))
                true
            }
            ParsedCommand.Kind.BOOKMARK_DAY -> {
                val summary = store.journalFor(store.today()).takeLast(8).joinToString(" ") { it.text }
                store.journal("bookmark", "Day bookmark. $summary")
                store.addNote("Day bookmark. $summary")
                say("I bookmarked the day, including apps visited, notes, and recommendations for a future screen reader. That screen reader is not built.")
                true
            }
            ParsedCommand.Kind.LIST_VOICES -> {
                say("Current Watson voice: ${tts.currentVoiceName()}. ${tts.listVoices()} Say next voice, or use voice, then part of the name. TalkBack keeps its own voice.")
                true
            }
            ParsedCommand.Kind.NEXT_VOICE -> {
                val spoken = tts.nextVoice()
                store.recordEvent("setting", spoken)
                say(spoken)
                true
            }
            ParsedCommand.Kind.CHOOSE_VOICE -> {
                val spoken = tts.chooseVoice(command.argument)
                store.recordEvent("setting", spoken)
                say(spoken)
                true
            }
            ParsedCommand.Kind.SPEECH_FASTER -> {
                val spoken = tts.setRate(true)
                store.recordEvent("setting", spoken)
                say(spoken)
                true
            }
            ParsedCommand.Kind.SPEECH_SLOWER -> {
                val spoken = tts.setRate(false)
                store.recordEvent("setting", spoken)
                say(spoken)
                true
            }
            ParsedCommand.Kind.VOLUME -> {
                say(VolumeControl.apply(context, command.argument))
                true
            }
            ParsedCommand.Kind.CHOOSE_THIS -> {
                chooseCurrent()
                true
            }
            ParsedCommand.Kind.SAVE_WHERE_WE_WERE -> {
                saveWhereWeWere()
                true
            }
            ParsedCommand.Kind.CARRY_ON_RESEARCH -> {
                carryOn(command.argument)
                true
            }
            ParsedCommand.Kind.RESEARCH -> {
                startResearch(command.argument.ifBlank { raw }, raw)
                true
            }
            ParsedCommand.Kind.ASK_GROK -> {
                store.setSkipGrokToday(false)
                if (store.hasGrokKey() && NetworkCheck.online(context)) {
                    startGrokResearch(command.argument.ifBlank { raw }.ifBlank { heldRequest() }, raw)
                } else {
                    say(OfflineReasoner.think(store.snapshot(), store.today(), raw, "Grok is optional and is not available just now."))
                    startResearch(command.argument.ifBlank { raw }.ifBlank { heldRequest() }, raw)
                }
                true
            }
            ParsedCommand.Kind.SKIP_GROK -> {
                store.setSkipGrokToday(true)
                store.recordEvent("setting", "don't ring Grok for the rest of today")
                say("I will not ring Grok for the rest of today, unless you ask Grok again. I will continue from saved notes.")
                true
            }
            ParsedCommand.Kind.FOLLOW_PLAN -> {
                followPlan(service)
                true
            }
            ParsedCommand.Kind.YOUTUBE_SEARCH -> {
                youtubeWithPlan(command.argument, raw)
                true
            }
            ParsedCommand.Kind.YOUTUBE_LINK -> {
                youtubeLinkWithPlan(command.argument.ifBlank { raw }, raw)
                true
            }
            ParsedCommand.Kind.LOST_REROUTE -> {
                lost(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.LIKE_THIS -> {
                val title = currentTitle(service)
                store.markLike(title, service?.guessUrl().orEmpty())
                remindedUnsaved = false
                say("I will remember that you like $title. If you move on without saving it, I will remind you.")
                true
            }
            ParsedCommand.Kind.DISLIKE_THIS -> {
                val title = currentTitle(service)
                store.recordEnjoyment(title, liked = false, kind = "activity")
                say("I will remember that you did not enjoy $title.")
                true
            }
            ParsedCommand.Kind.SHUFFLE_PLAYLIST -> {
                shufflePlaylist(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.DAY_TRACK -> {
                say(OfflineMind.dayTrack(store.snapshot(), store.today()))
                true
            }
            ParsedCommand.Kind.ENJOYMENT -> {
                say(OfflineMind.enjoyment(store.snapshot()))
                true
            }
            ParsedCommand.Kind.LOCAL_RECOMMEND -> {
                say(OfflineMind.recommend(store.snapshot()))
                true
            }
            ParsedCommand.Kind.HABITS -> {
                say(OfflineMind.habits(store.snapshot()))
                true
            }
            ParsedCommand.Kind.WHERE_WAS_I -> {
                val state = store.snapshot()
                say("Last place: ${state.lastPlace.ifBlank { "not recorded yet" }}. Last app: ${state.lastApp.ifBlank { "not recorded yet" }}.")
                true
            }
            ParsedCommand.Kind.RESEARCH_TRAIL -> {
                val trail = store.snapshot().trail
                if (trail.isEmpty()) say("The research trail is empty.")
                else say("Research trail. ${trail.takeLast(8).joinToString(". ")}")
                true
            }
            ParsedCommand.Kind.SAVE_RESEARCH_POINT -> {
                val title = currentTitle(service)
                store.saveItem("research", title, service?.guessUrl().orEmpty(), service?.visibleText().orEmpty(), "research point")
                store.journal("research-point", title)
                say("Saved this research point: $title.")
                true
            }
            ParsedCommand.Kind.DAILY_RULES -> {
                if (command.argument.isNotBlank()) {
                    store.update { it.copy(dailyRules = command.argument) }
                    say("Today's rules are saved.")
                } else {
                    val existing = store.snapshot().dailyRules
                    if (existing.isNotBlank()) say("Today's rules: $existing. Speak new rules if you want to change them.")
                    rulesCapture = true
                    say("Say today's rules.")
                }
                true
            }
            ParsedCommand.Kind.NEWS_MODE -> {
                if (service == null) say(needService())
                else {
                    val start = service.newsStart()
                    say("News reading. I skip some junk and start at the headline. $start Say next one for the next story.")
                }
                true
            }
            ParsedCommand.Kind.LAUNCH_APP -> {
                say(AppLaunch.launchByName(context, command.argument))
                store.journal("app", command.argument)
                true
            }
            ParsedCommand.Kind.FIND_FILE -> {
                say(FileFinder.findAndSpeak(context, command.argument))
                true
            }
            ParsedCommand.Kind.DOWNLOAD_PAGE -> {
                downloadPage(command.argument.ifBlank { raw }, service, raw)
                true
            }
            ParsedCommand.Kind.OPEN_DOWNLOADS -> {
                val downloads = store.snapshot().downloads
                if (downloads.isEmpty()) say("No saved downloads yet. Offline rescue uses pages you asked me to save.")
                else {
                    val first = downloads.last()
                    beginReading(first.title, first.text.ifBlank { first.title })
                }
                true
            }
            ParsedCommand.Kind.SCREEN_READER_REFUSED -> {
                say("A full screen reader is a future request. This version is a navigator. I will not start that build until you ask for it.")
                true
            }
            ParsedCommand.Kind.STUDY -> {
                startStudy(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.MOVE_ON, ParsedCommand.Kind.ESCAPE -> {
                leaveTopic(command.kind == ParsedCommand.Kind.ESCAPE)
                true
            }
            ParsedCommand.Kind.TANGENT -> {
                switchTangent(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.ITINERARY -> {
                val plan = store.snapshot().itinerary
                if (plan == null || plan.day != store.today()) say("No itinerary is saved for today.")
                else say("Today's itinerary, ${plan.title}. ${plan.items.joinToString(". ")}")
                true
            }
            ParsedCommand.Kind.STOCKTAKE -> {
                val state = store.snapshot()
                say(uk.pixelinteractor.app.reading.ReadingCore.stocktake(state.explore.topic.ifBlank { "today" }, state.items.size + state.downloads.size, state.readings.size, state.youtube.size))
                true
            }
            ParsedCommand.Kind.STAY_NUDGE -> {
                val disable = command.argument.contains("disable")
                store.update { it.copy(stayNudge = !disable) }
                store.recordEvent("setting", if (disable) "stay nudge off" else "stay nudge on")
                say(if (disable) "Stay-or-go nudge is off." else "Stay-or-go nudge is on. About every half hour I may ask whether you would like to stay.")
                true
            }
            ParsedCommand.Kind.CONFUSED -> {
                learningDetour(raw)
                true
            }
            ParsedCommand.Kind.NEXT_ARTICLE -> {
                nextSameSite()
                true
            }
            ParsedCommand.Kind.BEST_VIDEO -> {
                bestVideo()
                true
            }
            ParsedCommand.Kind.RETRAIN -> {
                retrain(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.CHESS -> {
                startChess(command.argument.ifBlank { raw })
                true
            }
            ParsedCommand.Kind.LOAD_MODEL -> {
                say(uk.pixelinteractor.app.reading.OfflineModel.status(context, store.snapshot().offlineModelPath))
                true
            }
            ParsedCommand.Kind.COLLECT_IDEAS -> {
                store.journal("ideas", raw)
                store.addNote("Idea: $raw")
                say("Idea collected and saved. Nothing collected is forgotten while the store has room.")
                true
            }
            ParsedCommand.Kind.CONTINUOUS_MODE -> {
                store.update { it.copy(watsonMode = "quiet") }
                store.recordEvent("setting", "quiet mode")
                say("Quiet mode. I will listen for context, including music, and I will not act on my own. Say interactive mode when you want me to act.")
                true
            }
            ParsedCommand.Kind.INTERACTIVE_MODE -> {
                store.update { it.copy(watsonMode = "interactive") }
                store.recordEvent("setting", "interactive mode")
                say("Interactive mode. I will look around, compare, advise, and then wait for your word before I act.")
                true
            }
            ParsedCommand.Kind.SMALL_BREAK -> {
                store.activeSession()?.let { store.saveSession(it) }
                store.update { it.copy(researchPaused = true) }
                store.recordEvent("setting", "research break")
                say("Take your small break. I kept the research place. You can play a song or two, add a song or a film to a list, then say resume research.")
                true
            }
            ParsedCommand.Kind.RESUME_AFTER_BREAK -> {
                store.update { it.copy(researchPaused = false) }
                carryOn("")
                true
            }
            ParsedCommand.Kind.SITE_FEEDBACK -> {
                val liked = command.argument != "poor"
                val title = currentTitle(service)
                val url = service?.guessUrl().orEmpty().ifBlank { store.snapshot().lastOpenedUrl }
                store.recordFeedback(title, url, liked, raw.ifBlank { title })
                say(if (liked) "I will remember that $title was good, and I will use that later." else "I will remember that $title was not good, and I will use that later.")
                true
            }
            ParsedCommand.Kind.TALKBACK_BACK -> {
                adviseThenWait(command, raw, service)
                true
            }
            ParsedCommand.Kind.FOLLOW_LINK -> {
                adviseThenWait(command, raw, service)
                true
            }
            ParsedCommand.Kind.DOCUMENT_MAP -> {
                val state = store.snapshot()
                say(uk.pixelinteractor.app.reading.DocumentReader.map(state.readingTitle.ifBlank { "this document" }, state.readingText))
                true
            }
            ParsedCommand.Kind.SKIP_SECTION -> {
                val state = store.snapshot()
                val parts = uk.pixelinteractor.app.reading.DocumentReader.paragraphs(state.readingText)
                val next = (state.readingIndex + 3).coerceAtMost((parts.size - 1).coerceAtLeast(0))
                store.update { it.copy(readingIndex = next) }
                say("Skipped ahead. ${parts.getOrElse(next) { "That is the end of this document." }}")
                true
            }
            ParsedCommand.Kind.VOICE_MEMO -> {
                adviseThenWait(command, raw, service)
                true
            }
            ParsedCommand.Kind.NEW_CONTACT -> {
                adviseThenWait(command, raw, service)
                true
            }
            ParsedCommand.Kind.SELECT_TEXT -> {
                adviseThenWait(command, raw, service)
                true
            }
            ParsedCommand.Kind.TAP_ADVICE -> {
                if (service == null) say(needService())
                else say(service.tapAdvice() + " Say the name if you want me to move focus there, then I will wait for yes.")
                true
            }
            ParsedCommand.Kind.READ_LINK_LIST -> {
                val links = store.snapshot().internalLinks
                if (links.isEmpty()) say("The internal link list is empty.")
                else say("Internal link list, ${links.size} items. ${links.take(20).joinToString(" ") { it.title }}. Say next one if you want more later.")
                true
            }
            ParsedCommand.Kind.CHESS_DIAGRAM -> {
                scanChessDiagram(command.argument.ifBlank { raw }, service)
                true
            }
            ParsedCommand.Kind.ADD_SONG -> {
                val title = command.argument.ifBlank { currentTitle(service) }
                store.update { it.copy(songList = (it.songList + title).distinct().takeLast(400)) }
                say("Added $title to the song list.")
                true
            }
            ParsedCommand.Kind.ADD_FILM -> {
                val title = command.argument.ifBlank { currentTitle(service) }
                store.update { it.copy(filmList = (it.filmList + title).distinct().takeLast(400)) }
                say("Added $title to the film list for later free time.")
                true
            }
            ParsedCommand.Kind.FILM_LIST -> {
                val films = store.snapshot().filmList
                if (films.isEmpty()) say("The film list is empty.")
                else say("Films for later free time. ${films.joinToString(". ")}")
                true
            }
            ParsedCommand.Kind.SONG_LIST -> {
                val songs = store.snapshot().songList
                if (songs.isEmpty()) say("The song list is empty.")
                else say("Song list. ${songs.joinToString(". ")}")
                true
            }
            ParsedCommand.Kind.CONFIRM_ADVICE -> {
                val pending = store.snapshot().pending
                if (pending == null) say("I am not waiting on an action just now.")
                else executePending(pending, service)
                true
            }
            ParsedCommand.Kind.SOURCE_DIRECTORY -> {
                say(uk.pixelinteractor.app.research.SourceDirectories.spokenChoice(command.argument.ifBlank { "research" }) + " Ask for the internal link list if you want the stored findings.")
                true
            }
            else -> false
        }
    }

    fun remindIfUnsaved(): Boolean {
        val like = store.snapshot().unsavedLike ?: return false
        if (remindedUnsaved) return false
        remindedUnsaved = true
        say("You haven't saved that. ${like.title}. Say save this if you want it kept, or next one to move on.")
        return true
    }

    fun nextInSession(service: WatsonAccessibilityService?): Boolean {
        if (chessActive) {
            chessNext()
            return true
        }
        val explore = store.snapshot().explore
        if (explore.active && explore.items.isNotEmpty()) {
            val next = (explore.index + 1).coerceAtMost(explore.items.lastIndex)
            store.saveExplore(explore.copy(index = next))
            readExploreItem(explore.items[next], next, explore.items.size)
            return true
        }
        val reading = store.snapshot()
        if (handsFree || reading.readingText.isNotBlank()) {
            return nextHandsFree()
        }
        val session = store.activeSession() ?: return false
        if (session.items.isEmpty()) return false
        val nextIndex = (session.index + 1).coerceAtMost(session.items.lastIndex)
        val updated = session.copy(index = nextIndex)
        store.saveSession(updated)
        speakItem(updated.items[nextIndex], nextIndex, updated.items.size)
        return true
    }

    fun skipInSession(): Boolean {
        return nextInSession(null)
    }

    fun researchActive(): Boolean = store.activeSession() != null || store.snapshot().readingText.isNotBlank() || store.todayPlan() != null

    fun speakHeldPlan() {
        val plan = store.heldPlan() ?: return
        val next = plan.instructions.getOrNull(plan.instructionIndex).orEmpty()
        val extra = if (next.isNotBlank()) " Next instruction: $next." else ""
        say("The held research plan from ${plan.day} is still stored. ${plan.nudge}$extra")
    }

    fun recordHeard(text: String) {
        store.recordTurn("heard", text)
    }

    fun recordSpoken(text: String) {
        store.recordTurn("watson", text)
    }

    fun onApp(pkg: String) {
        if (pkg.isBlank() || pkg == context.packageName) return
        store.update { it.copy(lastApp = pkg) }
        store.recordHabit(pkg, "opened")
        store.recordEvent("navigation", pkg)
        writeHabitGuesses()
    }

    fun widerPlan(appHint: String) {
        writeHabitGuesses()
        say(OfflineReasoner.widerPlan(store.snapshot(), store.today(), appHint))
    }

    fun handleLoose(raw: String): Boolean {
        val text = raw.trim()
        if (text.isBlank()) return false
        if (OffTopic.isOffTopic(store.snapshot(), text)) {
            returnFromOffTopic(text)
            return true
        }
        if (chessActive && text.contains("jump") && text.contains("move")) {
            val n = Regex("""\d+""").find(text)?.value?.toIntOrNull() ?: 20
            chessJump(if (text.contains("back")) -n else n)
            return true
        }
        if (chessActive && (text.contains("back to the game") || text.contains("return to the game"))) {
            chessReturn()
            return true
        }
        if (chessActive && text.startsWith("try ")) {
            val novel = text.removePrefix("try ").trim()
            val recorded = chessGames.getOrNull(chessIndex)?.moves?.getOrNull(chessMove).orEmpty()
            if (chessBoard.applySan(novel)) {
                say(uk.pixelinteractor.app.chess.ChessJudge.judgeNovel(recorded, novel, chessBoard))
            } else {
                say("That move was not accepted by the board bookkeeping.")
            }
            return true
        }
        if (looksLikeJournal(text)) {
            say(uk.pixelinteractor.app.research.JournalSpeak.speak(store.snapshot(), store.today()))
            return true
        }
        if (looksLikeRequest(text) || uk.pixelinteractor.app.research.RequestCleaner.topicFrom(text).isNotBlank()) {
            return false
        }
        if (text.isNotBlank()) {
            say(HeardRoute.unhandledSpoken(text, listIsActive()))
            return true
        }
        return false
    }

    private fun looksLikeJournal(text: String): Boolean {
        val value = text.lowercase()
        return value.contains("journal") || value.contains("journey")
    }

    private fun looksLikeRequest(text: String): Boolean {
        val value = text.lowercase()
        val cues = listOf(
            "read", "study", "find", "search", "open", "play", "next", "save", "recall",
            "research", "youtube", "chess", "volume", "journal", "note", "plan"
        )
        return cues.any { value.contains(it) }
    }

    private fun writeHabitGuesses() {
        val guesses = HabitGuess.guesses(store.snapshot(), store.today())
        guesses.forEach { guess ->
            val already = store.snapshot().notes.any { it.text == guess.note }
            if (!already) store.addSilentNote(guess.note)
        }
        guesses.filter { it.important && it.spoken.isNotBlank() }.take(1).forEach { say(it.spoken) }
    }

    private fun returnFromOffTopic(raw: String) {
        val local = OffTopic.wayBack(store.snapshot())
        say(local)
        if (!RequestTier.shouldRingGrok(ParsedCommand.Kind.RESEARCH, raw, shouldSkipGrok(raw), force = false)) {
            say(OfflineReasoner.converse(store.snapshot(), store.today(), raw))
            return
        }
        if (!store.hasGrokKey() || !NetworkCheck.online(context)) {
            val why = if (!store.hasGrokKey()) "No Grok key is stored, so I cannot ring Grok." else "There is no network, so I cannot ring Grok."
            say(OfflineReasoner.think(store.snapshot(), store.today(), raw, why))
            return
        }
        background {
            val plan = ringGrokForPlan("The user went off topic. Current plan: ${store.heldPlan()?.criteria}. Utterance: $raw. Explain how to get back on topic.")
            main.post {
                if (plan != null) {
                    holdPlan(plan, plan.items.ifEmpty { store.heldPlan()?.items.orEmpty() })
                    say(plan.nudge)
                } else {
                    say(OfflineReasoner.converse(store.snapshot(), store.today(), raw))
                }
            }
        }
    }

    private fun startResearch(criteria: String, raw: String) {
        if (ModeGate.isContinuous(store.snapshot().watsonMode)) {
            say("This is quiet mode. I am listening, not acting. Say interactive mode if you want me to research.")
            return
        }
        val value = raw.lowercase()
        if (value.contains("music search") || value.contains("music genre") || value.contains("switch to ")) {
            startMusicLoop(criteria, WatsonAccessibilityService.instance)
            return
        }
        say(OfflineReasoner.think(store.snapshot(), store.today(), criteria, "I am using onboard reasoning. Grok stays optional."))
        finishLocalResearch(criteria, "I looked around and compared sources.")
    }

    private fun startGrokResearch(criteria: String, raw: String) {
        say("I am looking up the first source. I will read it when it arrives.")
        background {
            val plan = ringGrokForPlan(
                "Make a curated list of varied accessible resources. Mix YouTube videos by link, academic institutions, Project Gutenberg, and specialised material where they fit. Request: $criteria"
            )
            val saved = store.snapshot().items + store.snapshot().downloads
            var items = plan?.items.orEmpty()
            var sourceNote = when {
                plan != null -> "Grok gave a nudge, and I am holding the plan. ${plan.nudge}"
                !store.hasGrokKey() -> OfflineReasoner.think(store.snapshot(), store.today(), criteria, "No Grok key is stored, so I cannot ring Grok.")
                !NetworkCheck.online(context) -> OfflineReasoner.think(store.snapshot(), store.today(), criteria, "There is no network, so I cannot ring Grok.")
                else -> OfflineReasoner.think(store.snapshot(), store.today(), criteria, "Grok did not return a plan.")
            }
            if (items.isEmpty()) {
                items = OfflineJudge.shortlist(criteria, saved, 40)
            }
            if (NetworkCheck.online(context) && plan == null) {
                val search = PageFetch.searchDuckDuckGo("$criteria accessible screen reader")
                if (search.ok) {
                    val hits = PageFetch.parseSearchHits(search.text, 40).map {
                        ShortItem(it.first, "Found on the web for your criteria. I have not fully read this page yet.", it.second, "web")
                    }
                    if (hits.isNotEmpty()) items = (hits + items).distinctBy { it.title.lowercase() }
                }
            }
            if (plan != null) holdPlan(plan, items)
            val session = ResearchSession(
                id = UUID.randomUUID().toString(),
                discipline = plan?.discipline ?: disciplineOf(criteria),
                criteria = plan?.criteria ?: criteria,
                items = items.ifEmpty {
                    listOf(ShortItem("No strong match", "Save notes as we go, or add a Grok key later.", "", "local"))
                },
                notes = plan?.nudge.orEmpty()
            )
            store.saveSession(session)
            autoSaveCurated(criteria, session.items)
            store.addTrail(criteria)
            // Research criteria are a command transcript, not a deliberate journal entry.
            main.post {
                showShortlist(session.items, !sandbox())
                val spokenItems = session.items.take(10)
                val spoken = spokenItems.mapIndexed { i, item -> "${i + 1}. ${item.title}. ${item.summary}" }.joinToString(" ")
                val more = if (session.items.size > spokenItems.size) " ${session.items.size - spokenItems.size} more are saved. Say next one or recall the list." else ""
                val mode = if (sandbox()) "Sandbox mode, so this list is voice only." else "The list is at the top of the Watson screen for TalkBack."
                val held = if (plan != null) " The plan is stored for this project. Say follow the plan, choose this one, or next one." else " Say choose this one, or next one."
                val advice = uk.pixelinteractor.app.research.ResearchAdvisor.advise(criteria, session.items, store.snapshot().siteFeedback)
                val brief = uk.pixelinteractor.app.research.ResearchBrief.spoken(criteria, session.items)
                collectedItems = session.items
                keptItems.clear()
                pageOffsets.keys.forEach { pageOffsets[it] = 0 }
                briefText = brief
                store.setPending(PendingAdvice("research-brief", criteria, advice.firstUrl, advice.firstTitle))
                say("$sourceNote $mode ${advice.spoken} $brief The list is saved. Say yes to continue, or ask a question about the brief.")
            }
        }
    }

    private fun finishLocalResearch(criteria: String, sourceNote: String) {
        background {
            val saved = store.snapshot().items + store.snapshot().downloads
            var items = OfflineJudge.shortlist(criteria, saved, 40)
            if (NetworkCheck.online(context)) {
                val search = PageFetch.searchDuckDuckGo(criteria)
                if (!search.ok && search.error.isNotBlank()) {
                    main.post { say(search.error + " I will use saved sources if I have them.") }
                } else if (search.ok) {
                    val hits = PageFetch.parseSearchHits(search.text, 40).map {
                        ShortItem(it.first, "Found on the web. Watson will read this page.", it.second, "web")
                    }
                    if (hits.isNotEmpty()) items = (hits + items).distinctBy { it.title.lowercase() }
                }
                val filmSearch = PageFetch.searchDuckDuckGo("$criteria documentary youtube")
                if (filmSearch.ok) {
                    val hits = PageFetch.parseSearchHits(filmSearch.text, 12).map {
                        ShortItem(it.first, "YouTube finding for listening.", it.second, "youtube")
                    }
                    if (hits.isNotEmpty()) items = (items + hits).distinctBy { it.title.lowercase() }
                }
            }
            val advice = uk.pixelinteractor.app.research.ResearchAdvisor.advise(criteria, items, store.snapshot().siteFeedback)
            val rankedItems = advice.ranked.map { it.item }
            val session = ResearchSession(
                id = UUID.randomUUID().toString(),
                discipline = disciplineOf(criteria),
                criteria = criteria,
                items = rankedItems
            )
            store.saveSession(session)
            autoSaveCurated(criteria, rankedItems)
            store.update { it.copy(internalLinks = (it.internalLinks + rankedItems.map { item -> LinkNote(item.title, item.url, item.summary) }).distinctBy { link -> link.url.ifBlank { link.title } }.takeLast(5000)) }
            store.addTrail(criteria)
            val brief = uk.pixelinteractor.app.research.ResearchBrief.spoken(criteria, rankedItems)
            collectedItems = rankedItems
            keptItems.clear()
            pageOffsets.keys.forEach { pageOffsets[it] = 0 }
            briefText = brief
            store.setPending(PendingAdvice("research-brief", criteria, advice.firstUrl, advice.firstTitle))
            main.post {
                showShortlist(rankedItems, !sandbox())
                say("$sourceNote ${advice.spoken} $brief The full link list is kept until you ask for it. Say yes to continue, or ask a question about the brief.")
            }
        }
    }

    private fun openAndReadFirst(items: List<ShortItem>, topic: String) {
        val candidates = items.filter { it.url.startsWith("http") }
        if (candidates.isEmpty()) {
            say("I could not find a website to read for $topic.")
            return
        }
        if (!NetworkCheck.online(context)) {
            say("There is no network, so I cannot reach the first website.")
            return
        }
        background {
            for (item in candidates.take(6)) {
                val youtube = item.url.contains("youtube.com") || item.url.contains("youtu.be")
                if (youtube) {
                    main.post {
                        say("This is a video item. ${item.title}. ${item.summary} Say play it if you want me to open it.")
                        store.setPending(PendingAdvice("play-item", item.title, item.url, item.title))
                    }
                    return@background
                }
                val article = uk.pixelinteractor.app.reading.ReadingCore.fetchArticle(item.url)
                if (!article.ok) continue
                store.saveReading(item.title, item.url, article.text.take(2000), uk.pixelinteractor.app.reading.ReadingCore.judgeMinutes(article.text))
                store.saveDownload(item.title, article.text.take(20000), item.url)
                fetchedPages += article.text.take(4000)
                main.post {
                    store.update { it.copy(lastOpenedUrl = item.url, startPoint = item.title) }
                    store.addNote("Read ${item.title}. ${item.url}")
                    beginHandsFree(item.title, item.url, article.text)
                }
                return@background
            }
            main.post {
                say("I found websites, but they returned no readable text or blocked fetching. Say open it to try the first one in the browser, or next source.")
                candidates.firstOrNull()?.let {
                    store.setPending(PendingAdvice("play-item", it.title, it.url, it.title))
                }
            }
        }
    }

    private fun chooseCurrent() {
        val session = store.activeSession()
        if (session == null || session.items.isEmpty()) {
            say("There is no shortlist to choose from.")
            return
        }
        val item = session.items[session.index.coerceIn(0, session.items.lastIndex)]
        store.journal("chose", item.title)
        store.addTrail(item.title)
        if (item.url.isNotBlank()) {
            openUrl(item.url, "Opening ${item.title}. I will start with the page as soon as it is open.")
        } else {
            beginReading(item.title, item.summary)
        }
    }

    private fun saveWhereWeWere() {
        val session = store.activeSession()
        if (session != null) store.saveSession(session)
        store.journal("saved-place", store.snapshot().lastPlace)
        say("Saved where we were, including the list, notes, and journal.")
    }

    private fun carryOn(argument: String) {
        val session = if (argument.isBlank()) store.activeSession() else store.sessionFor(argument) ?: store.activeSession()
        if (session == null) {
            say("I have no saved research to carry on with.")
            return
        }
        store.saveSession(session)
        showShortlist(session.items, !sandbox())
        val item = session.items.getOrNull(session.index)
        val plan = store.todayPlan()
        val held = if (plan != null) " Today's plan is still held. ${plan.nudge}" else ""
        say("Carrying on with ${session.discipline}. ${session.criteria}. ${item?.title.orEmpty()}. ${item?.summary.orEmpty()}$held")
    }

    private fun askGrok(prompt: String, force: Boolean) {
        if (!force && shouldSkipGrok(prompt)) {
            say(OfflineReasoner.think(store.snapshot(), store.today(), prompt, "You asked me not to ring Grok, so I am working from the phone."))
            finishLocalResearch(prompt, "I will still look up the first source and read it.")
            return
        }
        if (!store.hasGrokKey()) {
            say(OfflineReasoner.think(store.snapshot(), store.today(), prompt, "No Grok key is stored, so I cannot ring Grok. You can enter one later on the Watson screen."))
            store.heldPlan()?.let { holdPlan(it, it.items) }
            finishLocalResearch(prompt, "I will still open the first website and read it.")
            return
        }
        if (!NetworkCheck.online(context)) {
            say(OfflineReasoner.think(store.snapshot(), store.today(), prompt, "There is no network, so I cannot ring Grok or fetch a website."))
            store.heldPlan()?.let { plan ->
                holdPlan(plan, plan.items)
                say("The held plan from ${plan.day} is still stored. ${plan.nudge}")
            } ?: openDownloadsFallback()
            return
        }
        say("Asking Grok.")
        background {
            val plan = ringGrokForPlan(prompt)
            main.post {
                if (plan == null) {
                    say(OfflineReasoner.think(store.snapshot(), store.today(), prompt, "Grok did not return a plan."))
                    finishLocalResearch(prompt, "I will still open the first website and read it.")
                    return@post
                }
                holdPlan(plan, plan.items)
                val session = ResearchSession(
                    id = store.activeSession()?.id ?: UUID.randomUUID().toString(),
                    discipline = plan.discipline,
                    criteria = plan.criteria,
                    items = plan.items.ifEmpty { store.activeSession()?.items.orEmpty() },
                    notes = plan.nudge
                )
                if (session.items.isNotEmpty()) {
                    store.saveSession(session)
                    autoSaveCurated(plan.criteria.ifBlank { prompt }, session.items)
                }
                showShortlist(session.items, !sandbox())
                val spoken = session.items.mapIndexed { i, item -> "${i + 1}. ${item.title}. ${item.summary}" }.joinToString(" ")
                say("${plan.nudge} I am holding today's plan. $spoken Say follow the plan if you want the next instruction.")
            }
        }
    }

    private fun lost(raw: String) {
        saveWhereWeWereQuiet()
        store.journal("lost", raw)
        if (!shouldSkipGrok(raw) && store.hasGrokKey() && NetworkCheck.online(context)) {
            say("You are in ${store.snapshot().lastPlace.ifBlank { "this research" }}. I kept the journal and position. Asking Grok for a broad plan.")
            background {
                val plan = ringGrokForPlan(
                    "The user is lost and wants a broad plan to save the research day, then switch topic. Current place: ${store.snapshot().lastPlace}. Journal: ${store.journalFor(store.today()).takeLast(6).joinToString { it.text }}"
                )
                main.post {
                    if (plan != null) {
                        holdPlan(plan, plan.items)
                        say("${plan.nudge} I am holding the new plan for today.")
                    } else {
                        say(OfflineReasoner.think(store.snapshot(), store.today(), raw, "Grok did not return a plan."))
                        openDownloadsFallback()
                    }
                }
            }
        } else {
            val why = when {
                !NetworkCheck.online(context) -> "There is no network, so I cannot ring Grok."
                else -> "No Grok key is stored."
            }
            say("You are in ${store.snapshot().lastPlace.ifBlank { "this research" }}. I kept the journal and position. ${OfflineReasoner.think(store.snapshot(), store.today(), raw, why)}")
            openDownloadsFallback()
        }
    }

    private fun openDownloadsFallback() {
        val downloads = store.snapshot().downloads
        if (downloads.isEmpty()) {
            val notes = store.notesFor(store.today())
            if (notes.isEmpty()) say("No saved downloads yet. Say save this page while you still have a page open.")
            else say("Today's notes. ${notes.joinToString(" ") { it.text }}")
        } else {
            val first = downloads.last()
            beginReading(first.title, first.text.ifBlank { first.title })
        }
    }

    private fun saveCurrent(service: WatsonAccessibilityService?, category: String, favourite: Boolean) {
        val title = currentTitle(service)
        val url = service?.guessUrl().orEmpty()
        val text = service?.visibleText().orEmpty()
        val kind = if (favourite) "favourite" else "article"
        store.saveItem(kind, title, url, text, category)
        store.clearLike()
        remindedUnsaved = false
        store.journal("saved", "$title in $category")
        say("Saved $title in $category.")
        if (url.isNotBlank()) pendingList += LinkNote(title, url, category)
    }

    private fun savePosition(service: WatsonAccessibilityService?) {
        val title = currentTitle(service)
        val snippet = store.snapshot().readingText.let { text ->
            if (text.isBlank()) service?.visibleText()?.take(180).orEmpty()
            else paragraphs(text).getOrElse(store.snapshot().readingIndex) { text.take(180) }
        }
        val pin = store.savePinpoint(
            title = title,
            url = service?.guessUrl().orEmpty(),
            percent = service?.documentPercent ?: 0,
            snippet = snippet,
            paragraphIndex = store.snapshot().readingIndex
        )
        say("Saved a pinpoint in ${pin.title} at about ${pin.percent} percent. You can return without a screen reader by saying return to my place.")
    }

    private fun returnPosition(service: WatsonAccessibilityService?) {
        val pin = store.snapshot().pinpoints.lastOrNull()
        if (pin == null) {
            say("No pinpoint is saved yet.")
            return
        }
        val download = store.snapshot().downloads.lastOrNull { it.title == pin.title || it.url == pin.url }
        if (download != null && download.text.isNotBlank()) {
            store.update { it.copy(readingTitle = download.title, readingText = download.text, readingIndex = pin.paragraphIndex) }
            val para = paragraphs(download.text).getOrElse(pin.paragraphIndex) { pin.snippet }
            say("Returning to ${pin.title}. $para")
            return
        }
        if (service != null) {
            val jumps = (pin.percent / 5).coerceIn(0, 20)
            repeat(jumps) { service.jumpPercent(true) }
            say("Returning to ${pin.title}, about ${pin.percent} percent. ${pin.snippet}")
        } else {
            say("Saved place: ${pin.title}, ${pin.percent} percent. ${pin.snippet}")
        }
    }

    private fun appTrouble(service: WatsonAccessibilityService?) {
        if (service == null) {
            say(needService())
            return
        }
        val app = service.foregroundPackage.ifBlank { "this app" }
        val replica = service.screenReplica()
        val difficult = service.difficultControls()
        val labels = service.nodes().map { it.label }
        val local = KnownIssues.localAdvice(app, labels)
        say("Training copy of the screen. $replica $difficult $local")
        lastTrouble = "$replica $difficult"
        service.takeScreenBitmap { bitmap, error ->
            if (bitmap == null) {
                main.post { finishTrouble(app, labels, "", error.ifBlank { "No screenshot." }, false) }
            } else {
                OcrReader.read(bitmap) { ocr ->
                    main.post { finishTrouble(app, labels, ocr, "", true) }
                }
            }
        }
    }

    private fun finishTrouble(app: String, labels: List<String>, ocr: String, shotError: String, shotOk: Boolean) {
        if (ocr.isNotBlank()) say("Screenshot text: ${ocr.take(400)}")
        if (shotError.isNotBlank()) say(shotError)
        if (KnownIssues.tooHard(labels, ocr, shotOk)) {
            say("This looks too hard from here. Too few labels, and the screenshot did not give enough text.")
            return
        }
        if (!NetworkCheck.online(context)) {
            say("There is no network, so I cannot research known issues online. Strategy from the phone: ${KnownIssues.localAdvice(app, labels)} $lastTrouble")
            return
        }
        if (!RequestTier.shouldRingGrok(ParsedCommand.Kind.APP_TROUBLE, "app trouble", shouldSkipGrok(""), force = false)) {
            say("${OfflineReasoner.think(store.snapshot(), store.today(), "app trouble $app", "You asked me not to ring Grok, so I am working from the phone.")} Strategy from the phone: ${KnownIssues.localAdvice(app, labels)} ${OfflineMind.habits(store.snapshot())}")
            return
        }
        background {
            val plan = ringGrokForPlan("App trouble in $app. Screen replica: $lastTrouble. OCR: $ocr. Give a strategy Watson can follow.")
            val search = PageFetch.searchDuckDuckGo("$app accessibility TalkBack known issues")
            main.post {
                if (plan != null) {
                    holdPlan(plan, plan.items)
                    say("${plan.nudge} I am holding today's instructions for this app trouble.")
                }
                if (search.ok) {
                    val hits = PageFetch.parseSearchHits(search.text, 3)
                    if (hits.isEmpty()) say("I searched, but found no clear known-issue page. Strategy: map the page, jump to content, and tell me the control you want.")
                    else say("Known-issue search: ${hits.joinToString(" ") { it.first }}. Strategy: start with the named controls, skip junk, and ask me to tap a name.")
                } else {
                    say("Internet research failed. ${search.error} Strategy from the phone: ${KnownIssues.localAdvice(app, labels)}")
                }
            }
        }
    }

    private fun saveSeven(service: WatsonAccessibilityService?) {
        val session = store.activeSession()
        val fromSession = session?.items.orEmpty().map { LinkNote(it.title, it.url, it.summary) }
        val fromScreen = service?.nodes()?.filter { it.clickable && it.label.isNotBlank() }?.take(7)
            ?.map { LinkNote(it.label, service.guessUrl(), "from the current screen") }.orEmpty()
        val links = (pendingList + fromSession + fromScreen).distinctBy { it.title }.take(7)
        if (links.isEmpty()) {
            say("I have no links to save yet.")
            return
        }
        val saved = store.saveList("Saved list", links)
        pendingList.clear()
        say("Saved a list of ${saved.links.size} links with notes.")
    }

    private fun downloadPage(raw: String, service: WatsonAccessibilityService?, spoken: String) {
        val url = Regex("""https?://\S+""").find(raw)?.value
            ?: service?.guessUrl()
            ?: if (raw.contains("gutenberg", true)) "https://www.gutenberg.org/" else ""
        if (url.isBlank()) {
            say("Give me a web address, or open the page first.")
            return
        }
        if (!NetworkCheck.online(context)) {
            say("There is no network, so I cannot download that page.")
            return
        }
        say("Saving the page for offline reading. This is a simple phone action, so I am not ringing Grok.")
        fetchAndRead(url)
    }

    private fun fetchAndRead(url: String) {
        background {
            val fetched = PageFetch.get(url)
            main.post {
                if (!fetched.ok) {
                    say("Download failed. ${fetched.error}")
                    return@post
                }
                val text = PageFetch.visibleText(fetched.text).take(20000)
                val title = text.lineSequence().firstOrNull { it.length > 8 }?.take(80) ?: url
                store.saveDownload(title, text, url)
                store.saveItem("article", title, url, text, "course materials")
                beginReading(title, text)
            }
        }
    }

    private fun youtubeWithPlan(query: String, raw: String) {
        if (query.isBlank()) {
            say("Say search YouTube for, then the words. I open the search by link. I do not press YouTube buttons.")
            return
        }
        store.recordHabit("youtube", "search")
        openHeldUrl(YouTubeLinks.searchUrl(query), "Opening a YouTube search by link. This is a simple phone action, so I am not ringing Grok.")
    }

    private fun youtubeLinkWithPlan(raw: String, spoken: String) {
        store.recordHabit("youtube", "link")
        openYoutubeDirect(raw)
    }

    private fun shufflePlaylist(raw: String) {
        val playlist = YouTubeLinks.playlistUrl(raw)
        if (playlist != null) {
            openHeldUrl(playlist, "Opening the playlist by link. I cannot press shuffle inside YouTube.")
            return
        }
        say("I can open a playlist by link. I cannot press shuffle or other YouTube buttons, and I cannot read watch history.")
    }

    private fun openYoutubeDirect(raw: String) {
        YouTubeLinks.playlistUrl(raw)?.let {
            openHeldUrl(it, "Opening a YouTube playlist by link.")
            return
        }
        YouTubeLinks.videoUrl(raw)?.let {
            openHeldUrl(it, "Opening a YouTube video by link.")
            return
        }
        val query = raw.removePrefix("play ").trim()
        if (query.isNotBlank() && !query.contains("http")) {
            openHeldUrl(YouTubeLinks.searchUrl(query), "Opening a YouTube search by link.")
            return
        }
        say("Give me a YouTube search, a video link, or a playlist link. I do not press YouTube buttons, and I cannot read watch history.")
    }

    private fun recallList(query: String) {
        val list = store.findList(query)
        if (list == null) {
            say("I cannot find that saved list. ${DayRecall.context(store.snapshot(), store.today())}")
            return
        }
        val items = list.links.map { ShortItem(it.title, it.note, it.url, "saved-list") }
        store.saveSession(
            ResearchSession(
                id = UUID.randomUUID().toString(),
                discipline = list.title,
                criteria = list.title,
                items = items
            )
        )
        showShortlist(items, !sandbox())
        say("Recalling ${list.title}. ${items.mapIndexed { i, item -> "${i + 1}. ${item.title}. ${item.summary}" }.joinToString(" ")}")
    }

    private fun autoSaveCurated(topic: String, items: List<ShortItem>) {
        if (items.isEmpty()) return
        val title = topic.replace(Regex("\\s+"), " ").trim().take(80).ifBlank { "research list" }
        store.saveCuratedList(
            title,
            items.map { LinkNote(it.title, it.url, it.summary) },
            limit = items.size.coerceAtLeast(1)
        )
    }

    private fun followPlan(service: WatsonAccessibilityService?) {
        val plan = store.heldPlan()
        if (plan == null) {
            say("No Grok plan is held for this project.")
            return
        }
        val instruction = plan.instructions.getOrNull(plan.instructionIndex)
            ?: plan.steps.getOrNull(plan.instructionIndex)
        if (instruction.isNullOrBlank()) {
            val item = plan.items.getOrNull(plan.instructionIndex) ?: store.activeSession()?.items?.firstOrNull()
            if (item != null && item.url.isNotBlank()) {
                openHeldUrl(item.url, "Following today's plan. Opening ${item.title}.")
            } else {
                say("Today's plan has no further instruction I can follow. ${plan.nudge}")
            }
            return
        }
        store.saveDayPlan(plan.copy(instructionIndex = plan.instructionIndex + 1))
        val lower = instruction.lowercase()
        val url = Regex("""https?://\S+""").find(instruction)?.value
        when {
            url != null -> openHeldUrl(url, "Following today's plan. $instruction")
            lower.contains("youtube") -> {
                val query = instruction.substringAfter("for", instruction).trim()
                openHeldUrl(YouTubeLinks.searchUrl(query.ifBlank { plan.criteria }), "Following today's plan. Opening a YouTube search by link.")
            }
            lower.contains("save") -> say("Following today's plan. $instruction Say save this if you want the current page kept.")
            lower.contains("read") -> {
                val item = plan.items.firstOrNull()
                if (item != null && item.url.isNotBlank()) openHeldUrl(item.url, "Following today's plan. Opening ${item.title}.")
                else say("Following today's plan. $instruction")
            }
            else -> {
                say("Following today's plan. $instruction")
                if (service == null) {
                    // Spoken instruction held even if the accessibility service is off.
                }
            }
        }
    }

    private fun startStudy(raw: String) {
        val topic = raw.replace("i want to study something", "").replace("study something", "").replace("exploration mode", "").trim()
        if (topic.isBlank() || topic == "i want to study something") {
            awaitingStudyTopic = true
            say("What do you want to study?")
            return
        }
        val mode = uk.pixelinteractor.app.reading.ReadingCore.inferMode(raw)
        say("I take this as $mode. I am preparing a reading list. I will not tap or control the phone.")
        background {
            var items = emptyList<ShortItem>()
            if (NetworkCheck.online(context)) {
                val search = PageFetch.searchDuckDuckGo("$topic article blog youtube public domain")
                if (search.ok) {
                    val hits = PageFetch.parseSearchHits(search.text, 40).map {
                        ShortItem(it.first, "Found for study. Watson will read, not tap.", it.second, "web")
                    }
                    if (hits.isNotEmpty()) items = hits.distinctBy { it.title.lowercase() }
                }
            }
            items.forEach { item ->
                store.saveItem("source", item.title, item.url, item.summary, topic)
                if (item.source == "youtube" || item.url.contains("youtube")) {
                    store.saveYoutube(item.title, item.url, item.summary)
                }
            }
            store.saveExplore(uk.pixelinteractor.app.store.ExploreState(topic, items, 0, mode, true))
            store.saveCuratedList(topic, items.map { LinkNote(it.title, it.url, it.summary) }, items.size.coerceAtLeast(1))
            store.saveItinerary("$mode: $topic", items.map { it.title })
            main.post {
                if (items.isEmpty()) {
                    say("I could not find study sources for $topic. Try a Wikipedia search.")
                    return@post
                }
                showShortlist(items, !sandbox())
                say("Study list saved with ${items.size} items. I will judge 1 to 5 minutes for each. Say next one to advance.")
                readExploreItem(items.first(), 0, items.size)
            }
        }
    }

    private fun readExploreItem(item: ShortItem, index: Int, total: Int) {
        background {
            val fetched = if (item.url.startsWith("http") && NetworkCheck.online(context) && !item.url.contains("youtube.com/results")) {
                uk.pixelinteractor.app.reading.ReadingCore.fetchReadable(item.url)
            } else false to item.summary
            val text = if (fetched.first) fetched.second else item.summary
            val salient = uk.pixelinteractor.app.reading.ReadingCore.salient(text, store.snapshot().explore.topic)
            val minutes = uk.pixelinteractor.app.reading.ReadingCore.judgeMinutes(salient)
            store.saveReading(item.title, item.url, salient, minutes)
            if (item.url.contains("youtube")) store.saveYoutube(item.title, item.url, item.summary)
            main.post {
                val already = if (store.alreadyRead(item.url, item.title)) " This was already in the log, so I am not treating it as new work." else ""
                say("Item ${index + 1} of $total. ${item.title}. I judge about $minutes minutes.$already $salient")
                if (uk.pixelinteractor.app.reading.ReadingCore.isLong(salient)) {
                    awaitingPrompt = true
                    say(store.snapshot().studyPrompt)
                } else {
                    say("Short reading, so no pause. Say next one when you want the next item.")
                }
            }
        }
    }

    private fun leaveTopic(escape: Boolean) {
        chessActive = false
        store.saveExplore(store.snapshot().explore.copy(active = false))
        store.journal("leave", store.snapshot().explore.topic)
        say(if (escape) "I will help you leave this problem. You do not have to return to it. Name a different topic when you are ready." else "Moving on. The log is saved. Name the next topic.")
    }

    private fun switchTangent(topic: String) {
        leaveTopic(false)
        say("Switching to $topic. I will read salient content, note unanswered questions, and save a few videos or playlists in the log. I cannot press controls.")
        startStudy(topic)
    }

    private fun learningDetour(raw: String) {
        val topic = store.snapshot().explore.topic.ifBlank { raw }
        say("You sound confused about $topic. I will take a learning detour and read a simpler source. I will not tap.")
        startStudy("introduction to $topic")
    }

    private fun nextSameSite() {
        val last = store.snapshot().readings.lastOrNull()
        if (last == null) {
            say("No article has been read yet.")
            return
        }
        val host = last.url.substringAfter("://").substringBefore("/")
        val next = store.snapshot().items.firstOrNull { it.url.contains(host) && it.title != last.title }
        if (next == null) say("I have no other saved article from $host yet.")
        else readExploreItem(ShortItem(next.title, next.notes.ifBlank { next.text }, next.url, next.kind), 0, 1)
    }

    private fun bestVideo() {
        val topic = store.snapshot().explore.topic.ifBlank { store.snapshot().lastPlace }
        val hit = store.snapshot().youtube.maxByOrNull { ref ->
            uk.pixelinteractor.app.research.OfflineJudge.tokens(topic).count { ref.title.lowercase().contains(it) || ref.description.lowercase().contains(it) }
        }
        if (hit == null) say("No YouTube reference is stored yet. I can search by title and link, and I cannot press YouTube controls.")
        else say("Best stored match: ${hit.title}. ${hit.description} ${hit.url}. This is a judgment from titles and descriptions, not from watching the video.")
    }

    private fun retrain(raw: String) {
        if (shouldSkipGrok(raw)) {
            say(OfflineReasoner.think(store.snapshot(), store.today(), raw, "You asked me not to use Grok, so I am working from the phone."))
            return
        }
        askGrok("Look on the internet with this user input and give a subjective judgment: $raw", force = true)
    }

    private fun startChess(raw: String) {
        say("Chess is one use of the reading core. I will hold the game in memory from move lists. I will not scan a board or tap.")
        background {
            var games = uk.pixelinteractor.app.chess.ChessLibrary.starter
            val url = Regex("""https?://\S+""").find(raw)?.value
            if (url != null && NetworkCheck.online(context)) {
                val fetched = PageFetch.get(url)
                if (fetched.ok) {
                    val parsed = uk.pixelinteractor.app.chess.PgnParser.parseMany(fetched.text)
                    if (parsed.isNotEmpty()) games = parsed + games
                }
            }
            val ranked = uk.pixelinteractor.app.chess.ChessJudge.rank(
                games,
                wantBlackWin = raw.contains("black"),
                wantLong = raw.contains("long") || raw.contains("150"),
                wantOpposite = raw.contains("opposite")
            )
            chessGames = ranked
            chessIndex = 0
            chessActive = ranked.isNotEmpty()
            main.post {
                if (ranked.isEmpty()) {
                    say("No games are loaded.")
                    return@post
                }
                val top = ranked.first()
                say("I found ${ranked.size} stored games. Top pick: ${top.white} against ${top.black}, ${top.moves.size} moves, result ${top.result}. Say choose this one, or next one for the next game.")
                loadChessGame(top)
            }
        }
    }

    private fun loadChessGame(game: uk.pixelinteractor.app.chess.PgnGame) {
        chessBoard.reset()
        chessRecorded.reset()
        chessMove = 0
        game.moves.take(1).forEach {
            chessBoard.applySan(it)
            chessRecorded.applySan(it)
        }
        chessMove = 1.coerceAtMost(game.moves.size)
        val poker = store.snapshot().notes.joinToString(" ") { it.text }
        say(uk.pixelinteractor.app.chess.ChessJudge.commentary(game, chessBoard, poker))
    }

    private fun chessNext() {
        val game = chessGames.getOrNull(chessIndex) ?: return
        if (chessMove < game.moves.size) {
            val san = game.moves[chessMove]
            chessBoard.applySan(san)
            chessRecorded.applySan(san)
            chessMove++
            say("Move $chessMove, $san. ${chessBoard.describe()}")
        } else if (chessIndex < chessGames.lastIndex) {
            chessIndex++
            say("Next game.")
            loadChessGame(chessGames[chessIndex])
        } else {
            say("That was the last stored game. Say move on to switch topics, or save.")
        }
    }

    fun chessJump(plies: Int) {
        val game = chessGames.getOrNull(chessIndex) ?: return
        chessBoard.reset()
        val target = (chessMove + plies).coerceIn(0, game.moves.size)
        game.moves.take(target).forEach { chessBoard.applySan(it) }
        chessMove = target
        say("Jumped to move $chessMove. ${chessBoard.describe()}")
    }

    fun chessReturn() {
        chessBoard.restore(chessRecorded.snapshot())
        say("Back to the recorded game. ${chessBoard.describe()}")
    }

    private fun shouldSkipGrok(raw: String): Boolean {
        if (GrokGate.asksAgain(raw)) {
            store.setSkipGrokToday(false)
            return false
        }
        return GrokGate.refuses(raw) || store.skipGrokToday()
    }

    private fun ringGrokForPlan(prompt: String): DayPlan? {
        if (!store.hasGrokKey() || !NetworkCheck.online(context)) return null
        val (reply, plan) = GrokClient.askPlan(store.grokKey(), prompt, store.today())
        if (!reply.ok || plan == null) return null
        store.journal("grok", plan.nudge.take(200))
        return plan
    }

    private fun holdPlan(plan: DayPlan, items: List<ShortItem>) {
        val held = plan.copy(items = items.ifEmpty { plan.items }, day = store.today())
        store.saveDayPlan(held)
        if (held.items.isNotEmpty()) {
            store.saveSession(
                ResearchSession(
                    id = store.activeSession()?.id ?: UUID.randomUUID().toString(),
                    discipline = held.discipline,
                    criteria = held.criteria,
                    items = held.items,
                    notes = held.nudge
                )
            )
        }
    }

    private fun heldRequest(): String {
        return store.heldPlan()?.request ?: store.activeSession()?.criteria ?: "Continue today's research."
    }

    private fun openHeldUrl(url: String, spoken: String) {
        openUrl(url, spoken)
    }

    private fun beginReading(title: String, text: String) {
        store.update { it.copy(readingTitle = title, readingText = text, readingIndex = 0, lastPlace = title, startPoint = title) }
        val first = paragraphs(text).firstOrNull() ?: text.take(300)
        val map = if (uk.pixelinteractor.app.reading.ReadingCore.isLong(text)) {
            " " + uk.pixelinteractor.app.reading.DocumentReader.map(title, text)
        } else ""
        say("Reading $title. $first$map Say next one to continue, skip this section, or save this position.")
    }

    private fun speakNotes(day: String, label: String) {
        val notes = store.notesFor(day)
        if (notes.isEmpty()) say("No notes for $label.")
        else say("$label notes. ${notes.joinToString(" ") { it.text }}")
    }

    private fun speakItem(item: ShortItem, index: Int, total: Int) {
        say("${index + 1} of $total. ${item.title}. ${item.summary}")
    }

    private fun currentTitle(service: WatsonAccessibilityService?): String {
        val heading = service?.nodes()?.firstOrNull { it.heading && it.label.isNotBlank() }?.label
        return heading
            ?: service?.visibleText()?.lineSequence()?.firstOrNull()
            ?: store.snapshot().readingTitle.ifBlank { service?.foregroundPackage ?: "this page" }
    }

    private fun saveWhereWeWereQuiet() {
        store.activeSession()?.let { store.saveSession(it) }
        store.journal("saved-place", store.snapshot().lastPlace)
    }

    private fun disciplineOf(criteria: String): String {
        val words = OfflineJudge.tokens(criteria)
        return words.take(3).joinToString(" ").ifBlank { "research" }
    }

    private fun paragraphs(text: String): List<String> {
        return text.split(Regex("\\n+")).map { it.trim() }.filter { it.length > 20 }.ifEmpty { listOf(text.take(400)) }
    }

    private fun startMultiAi(topic: String) {
        if (ModeGate.isContinuous(store.snapshot().watsonMode)) {
            say("This is quiet mode. Say interactive mode before multi-AI research.")
            return
        }
        say(multiAi.start(topic.ifBlank { "this topic" }))
    }

    private fun handleMultiAi(command: ParsedCommand, text: String, service: WatsonAccessibilityService?): Boolean {
        val value = text.lowercase().trim()
        if (value == "cancel" || value.contains("stop loop") || value.contains("exit loop")) {
            waitingForNextAi = false
            multiAi.reset()
            uk.pixelinteractor.app.WatsonSession.hideEmbedded?.invoke()
            say("Multi-AI loop stopped.")
            return true
        }
        if (value == "skip" || value.contains("skip this ai")) {
            waitingForNextAi = false
            val spoken = multiAi.skipCurrent()
            say(spoken)
            if (multiAi.stage == uk.pixelinteractor.app.research.MultiAiLoop.Stage.HANDOFF) {
                copyPromptAndOpen(service)
            }
            return true
        }
        if (waitingForNextAi && (value.contains("next ai") || command.kind == ParsedCommand.Kind.YES)) {
            waitingForNextAi = false
            copyPromptAndOpen(service)
            return true
        }
        when (multiAi.stage) {
            uk.pixelinteractor.app.research.MultiAiLoop.Stage.INTERVIEW -> {
                say(multiAi.answerInterview(text))
                if (multiAi.stage == uk.pixelinteractor.app.research.MultiAiLoop.Stage.CONFIRM) {
                    multiAi.setShapedPrompt(
                        uk.pixelinteractor.app.research.LocalBrain.shapePrompt(multiAi.topic, multiAi.interviewAnswers)
                    )
                    say("I shaped the question as: ${multiAi.shapedPrompt}. Say yes to copy it and open ${multiAi.current()?.name}.")
                }
                return true
            }
            uk.pixelinteractor.app.research.MultiAiLoop.Stage.CONFIRM -> {
                if (command.kind == ParsedCommand.Kind.YES || command.kind == ParsedCommand.Kind.CONFIRM_ADVICE || value.contains("yes")) {
                    copyPromptAndOpen(service)
                    return true
                }
                multiAi.setShapedPrompt(text)
                say("Updated question: ${multiAi.shapedPrompt}. Say yes to copy it and open ${multiAi.current()?.name}.")
                return true
            }
            uk.pixelinteractor.app.research.MultiAiLoop.Stage.AWAIT_CAPTURE,
            uk.pixelinteractor.app.research.MultiAiLoop.Stage.HANDOFF -> {
                if (command.kind == ParsedCommand.Kind.MULTI_AI_CAPTURE || value.contains("capture") || value.contains("got it") || value.contains("collect that") || value.contains("next ai")) {
                    captureCurrentAi(service)
                    return true
                }
            }
            else -> {}
        }
        if (command.kind == ParsedCommand.Kind.MULTI_AI_COMPARE || value.contains("compare")) {
            compareMultiAi()
            return true
        }
        if (command.kind == ParsedCommand.Kind.MULTI_AI_SHUFFLE || value.contains("shuffle") || value == "next answer") {
            say(multiAi.shuffle())
            return true
        }
        if (command.kind == ParsedCommand.Kind.MULTI_AI_WHAT || value.startsWith("what did ")) {
            say(multiAi.whatDid(text))
            return true
        }
        return multiAi.stage != uk.pixelinteractor.app.research.MultiAiLoop.Stage.IDLE &&
            multiAi.stage != uk.pixelinteractor.app.research.MultiAiLoop.Stage.COMPARE
    }

    private fun copyPromptAndOpen(service: WatsonAccessibilityService?) {
        val prompt = multiAi.confirmPrompt()
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Watson question", prompt))
        } catch (_: Exception) {
            say("I could not copy the question to the clipboard.")
        }
        val site = multiAi.current()
        if (site == null) {
            say("There is no AI site left on the shortlist.")
            return
        }
        val route = uk.pixelinteractor.app.research.AiBrowserRoute.modeFor(
            site,
            forceChrome = uk.pixelinteractor.app.WatsonSession.forceChrome
        )
        uk.pixelinteractor.app.WatsonSession.forceChrome = false
        if (route == uk.pixelinteractor.app.research.AiBrowserRoute.Mode.EMBEDDED &&
            uk.pixelinteractor.app.WatsonSession.openEmbedded != null
        ) {
            multiAi.handedOff()
            uk.pixelinteractor.app.WatsonSession.openEmbedded?.invoke(site.url, site.name, prompt)
            return
        }
        openAiSite(site.url)
        main.postDelayed({
            val focus = WatsonAccessibilityService.instance?.focusPromptBox()
                ?: service?.focusPromptBox()
                ?: "I cannot see the input box yet."
            say("$focus ${multiAi.handedOff()}")
        }, 2200)
    }

    fun fallbackAiToChrome(url: String) {
        say("This site needs Chrome. I am opening it there.")
        openAiSite(url.ifBlank { multiAi.current()?.url.orEmpty() })
        main.postDelayed({
            val focus = WatsonAccessibilityService.instance?.focusPromptBox() ?: "I cannot see the input box yet."
            say("$focus Focus is on the input box for ${multiAi.current()?.name}. Your question is copied; submit with TalkBack, then say capture when the reply is ready.")
        }, 2200)
    }

    private fun openAiSite(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val chrome = Intent(intent).setPackage("com.android.chrome")
            try {
                context.startActivity(chrome)
            } catch (_: Exception) {
                context.startActivity(intent)
            }
            store.recordEvent("navigation", url)
        } catch (_: Exception) {
            say("I could not open that AI site in Chrome.")
        }
    }

    private fun captureCurrentAi(service: WatsonAccessibilityService?) {
        if (uk.pixelinteractor.app.WatsonSession.embeddedOpen && uk.pixelinteractor.app.WatsonSession.captureEmbedded != null) {
            uk.pixelinteractor.app.WatsonSession.captureEmbedded?.invoke { reply ->
                if (reply.length < 20) {
                    say("I could not read a reply from the embedded page yet. Say capture again when the answer is ready.")
                } else {
                    say(multiAi.capture(reply))
                    summariseCaptured()
                }
            }
            return
        }
        val reply = WatsonAccessibilityService.instance?.captureAiReply()
            ?: service?.captureAiReply()
            ?: ""
        if (reply.length < 20) {
            say("I could not read a reply from this screen yet. Stay with TalkBack, then say capture again.")
            return
        }
        say(multiAi.capture(reply))
        bringWatsonForward()
        main.postDelayed({ summariseCaptured() }, 1200)
    }

    private fun bringWatsonForward() {
        try {
            val intent = Intent(context, uk.pixelinteractor.app.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun summariseCaptured() {
        val site = multiAi.current()?.name ?: return
        val reply = multiAi.captures[site].orEmpty()
        background {
            val summary = uk.pixelinteractor.app.research.LocalBrain.summariseOne(site, reply)
            main.post {
                val spoken = multiAi.summarised(summary.ifBlank { reply.take(280) })
                say(spoken)
                if (multiAi.stage == uk.pixelinteractor.app.research.MultiAiLoop.Stage.HANDOFF) {
                    waitingForNextAi = true
                    afterSpeech {
                        if (waitingForNextAi && multiAi.stage == uk.pixelinteractor.app.research.MultiAiLoop.Stage.HANDOFF) {
                            waitingForNextAi = false
                            copyPromptAndOpen(WatsonAccessibilityService.instance)
                        }
                    }
                }
            }
        }
    }

    private fun compareMultiAi() {
        background {
            val foreground = uk.pixelinteractor.app.WatsonSession.watsonInForeground
            val comparison = uk.pixelinteractor.app.research.LocalBrain.compareSummaries(multiAi.summaries)
            main.post { say(multiAi.compareSpoken(comparison)) }
        }
    }

    private fun currentPlace(service: WatsonAccessibilityService?): String {
        return service?.currentPlace()
            ?: store.snapshot().lastApp.ifBlank { store.snapshot().lastPlace.ifBlank { "this place" } }
    }

    private fun saveNoteHere(text: String, service: WatsonAccessibilityService?, speakNow: Boolean) {
        val place = currentPlace(service)
        store.addNote("Here, against $place: $text")
        store.recordEvent("note", place)
        if (speakNow) say("Note saved here, against $place.")
    }

    private fun beginLoop(items: List<ShortItem>, topic: String, service: WatsonAccessibilityService?) {
        loopItems = items
        loopLane = ""
        loopCategory = topic
        loopStage = "ask-lane"
        loopApps.clear()
        service?.openAppPackages()?.forEach { trackOpenApp(it) }
        service?.foregroundPackage?.let { trackOpenApp(it) }
        say(uk.pixelinteractor.app.research.CuratedLanes.spoken(items))
        armChime()
    }

    private fun handleLoopSpeech(text: String, service: WatsonAccessibilityService?): Boolean {
        val value = text.lowercase()
        if (value.contains("done") || value.contains("that's enough") || value.contains("thats enough")) {
            sealLoop("You said done.")
            return true
        }
        if (loopStage == "ask-lane") {
            val lane = uk.pixelinteractor.app.research.CuratedLanes.detectLane(value)
            if (lane != null) {
                loopLane = lane
                loopStage = "ask-category"
                say("Sticking with $lane. Name a rough category, and I will narrow the list and skip the rest.")
                armChime()
                return true
            }
            loopCategory = text
            loopStage = "discuss"
            presentPicks()
            return true
        }
        if (loopStage == "ask-category") {
            loopCategory = text
            loopStage = "discuss"
            presentPicks()
            return true
        }
        if (loopStage == "discuss") {
            val pick = loopItems.firstOrNull { value.contains(it.title.lowercase().take(18)) }
                ?: if (value.contains("first") || value.contains("yes") || value.contains("that one") || value.contains("open")) loopItems.firstOrNull() else null
            if (uk.pixelinteractor.app.reading.HandsFreeReading.wantsRead(value) || pick != null) {
                landOnItem(pick ?: loopItems.first())
                return true
            }
            presentPicks()
            return true
        }
        return false
    }

    private fun presentPicks() {
        val narrowed = uk.pixelinteractor.app.research.CuratedLanes.narrow(loopItems, loopLane, loopCategory)
        loopItems = narrowed.ifEmpty { loopItems }
        val picks = loopItems.take(4)
        say("I narrowed the list and skipped the rest. Best picks: ${picks.mapIndexed { i, item -> "${i + 1}. ${item.title}" }.joinToString(". ")}. We can discuss these. Say the one you want, or say done.")
        armChime()
    }

    private fun landOnItem(item: ShortItem) {
        loopStage = "reading"
        val video = item.url.contains("youtube.com") || item.url.contains("youtu.be") || item.source == "youtube"
        val audio = item.url.contains(".mp3") || item.summary.contains("podcast", true)
        if (video || audio) {
            say("This is a ${if (video) "video" else "audio"} item. ${item.title}. ${item.summary} Say play it if you want me to open it.")
            store.setPending(PendingAdvice("play-item", item.title, item.url, item.title))
            return
        }
        if (item.url.startsWith("http")) {
            openAndReadFirst(listOf(item) + loopItems.filter { it.url != item.url }, item.title)
        } else {
            beginReading(item.title, item.summary)
            sealLoop("A key passage has been read.")
        }
    }

    fun readScreenAloud(service: WatsonAccessibilityService?) {
        val text = service?.articleTextFromScreen().orEmpty()
        if (text.length < 40) {
            say("I could not collect enough article text from this screen. Browser bars and menus were left out. Say open it if you want the page in the browser.")
            return
        }
        beginHandsFree(service?.currentPlace() ?: "this page", "", text)
    }

    private fun startHandsFreeRead(item: ShortItem) {
        if (!NetworkCheck.online(context)) {
            say("There is no network, so I cannot fetch ${item.title}. Say open it if you want the browser.")
            return
        }
        say("I am fetching the cleaned article for ${item.title}. I will read it here, without opening the browser unless you ask.")
        background {
            val article = uk.pixelinteractor.app.reading.ReadingCore.fetchArticle(item.url)
            main.post {
                if (!article.ok) {
                    say("${article.reason} I can open ${item.title} in the browser if you say open it.")
                    store.setPending(PendingAdvice("play-item", item.title, item.url, item.title))
                    return@post
                }
                fetchedPages += article.text.take(4000)
                store.saveReading(item.title, item.url, article.text.take(2000), uk.pixelinteractor.app.reading.ReadingCore.judgeMinutes(article.text))
                store.saveDownload(item.title, article.text.take(20000), item.url)
                beginHandsFree(item.title, item.url, article.text)
            }
        }
    }

    private fun beginHandsFree(title: String, url: String, text: String) {
        handsFree = true
        handsFreePaused = false
        store.update { it.copy(readingTitle = title, readingText = text, readingIndex = 0, lastOpenedUrl = url.ifBlank { it.lastOpenedUrl }, startPoint = title) }
        val parts = paragraphs(text)
        say("Reading $title, hands-free. ${parts.firstOrNull() ?: text.take(400)}")
        sayMore("Say next or keep reading to continue, next source to skip, pause to stop, or ask a question about what I read.")
    }

    private fun handleHandsFree(text: String, service: WatsonAccessibilityService?): Boolean {
        return when (uk.pixelinteractor.app.reading.HandsFreeReading.actionFor(text)) {
            uk.pixelinteractor.app.reading.HandsFreeReading.Action.PAUSE -> {
                handsFreePaused = true
                say("Paused. Say keep reading when you want more.")
                true
            }
            uk.pixelinteractor.app.reading.HandsFreeReading.Action.CONTINUE -> {
                handsFreePaused = false
                nextHandsFree()
                true
            }
            uk.pixelinteractor.app.reading.HandsFreeReading.Action.SKIP_SOURCE -> {
                handsFree = false
                val next = loopItems.drop(1).firstOrNull()
                if (next != null) {
                    loopItems = loopItems.drop(1)
                    landOnItem(next)
                } else say("There is no next source.")
                true
            }
            uk.pixelinteractor.app.reading.HandsFreeReading.Action.OPEN -> {
                val url = store.snapshot().lastOpenedUrl
                if (url.isNotBlank()) openUrl(url, "Opening it in the browser.")
                else say("I have no address to open.")
                true
            }
            uk.pixelinteractor.app.reading.HandsFreeReading.Action.ASK -> {
                background {
                    val answer = uk.pixelinteractor.app.research.ResearchBrief.answer(text, briefText, fetchedPages + store.snapshot().readingText)
                    main.post { say(answer) }
                }
                true
            }
            else -> false
        }
    }

    private fun nextHandsFree(): Boolean {
        val state = store.snapshot()
        val parts = paragraphs(state.readingText)
        if (parts.isEmpty()) return false
        val next = state.readingIndex + 1
        if (next > parts.lastIndex) {
            say("That is the end of this article. Say next source, or done.")
            return true
        }
        store.update { it.copy(readingIndex = next) }
        sayMore(parts[next])
        return true
    }

    private fun landAfterOpen(item: ShortItem) {
        val service = WatsonAccessibilityService.instance
        val comments = service?.importantComments().orEmpty()
        val landed = service?.landNearPlay() ?: "The screen should be open. TalkBack can take it from here."
        say("$comments $landed")
        sealLoop("Landed near the play control for ${item.title}.")
    }

    private fun startMusicLoop(topic: String, service: WatsonAccessibilityService?) {
        val pieces = MusicRecommender.recommend(topic, store.snapshot().music)
        val items = pieces.map {
            ShortItem(it.title, "${it.composer}, ${it.mood}, ${it.era}", YouTubeLinks.searchUrl("${it.title} ${it.composer}"), "youtube")
        }
        say("Music genre switch. I curated ${items.size} pieces for $topic.")
        beginLoop(items, topic, service)
    }

    private fun sealLoop(reason: String) {
        if (loopStage.isBlank() && loopApps.isEmpty()) {
            say("There is no open loop to seal.")
            return
        }
        val apps = (loopApps + (WatsonAccessibilityService.instance?.openAppPackages().orEmpty())).distinct()
        val appBit = if (apps.isEmpty()) "No other open apps were tracked." else "Open apps tracked: ${apps.joinToString(", ")}."
        say("Loop sealed. $reason $appBit")
        loopStage = ""
        loopLane = ""
        loopItems = emptyList()
        loopApps.clear()
        chimePosted = false
    }

    private fun armChime() {
        chimePosted = true
        main.postDelayed({
            if (chimePosted && loopStage.isNotBlank() && loopStage != "landing") {
                uk.pixelinteractor.app.speech.Chime.play()
                say("I am still waiting for your answer.")
            }
        }, 10_000)
    }

    private fun needsAdvice(kind: ParsedCommand.Kind): Boolean {
        return kind in setOf(
            ParsedCommand.Kind.APP_SWITCHER,
            ParsedCommand.Kind.LAUNCH_APP,
            ParsedCommand.Kind.LAUNCH_GEMINI,
            ParsedCommand.Kind.LAUNCH_CHATGPT,
            ParsedCommand.Kind.ACROBAT,
            ParsedCommand.Kind.ACROBAT_JUMP,
            ParsedCommand.Kind.TAP,
            ParsedCommand.Kind.RESEARCH,
            ParsedCommand.Kind.STUDY,
            ParsedCommand.Kind.YOUTUBE_SEARCH,
            ParsedCommand.Kind.YOUTUBE_LINK,
            ParsedCommand.Kind.NEW_CONTACT,
            ParsedCommand.Kind.SELECT_TEXT,
            ParsedCommand.Kind.TAKE_NOTE,
            ParsedCommand.Kind.VOICE_MEMO,
            ParsedCommand.Kind.FOLLOW_LINK,
            ParsedCommand.Kind.TALKBACK_BACK,
            ParsedCommand.Kind.FILL_FORM,
            ParsedCommand.Kind.CHOOSE_THIS
        )
    }

    private fun adviseThenWait(command: ParsedCommand, raw: String, service: WatsonAccessibilityService?) {
        if (command.kind == ParsedCommand.Kind.RESEARCH || command.kind == ParsedCommand.Kind.STUDY) {
            startResearch(command.argument.ifBlank { raw }, raw)
            return
        }
        val screen = service?.mapPage(sandbox()).orEmpty()
        val options = service?.nodes()?.filter { it.clickable && it.label.isNotBlank() }?.map { it.label }?.distinct()?.take(6).orEmpty()
        val action = when (command.kind) {
            ParsedCommand.Kind.APP_SWITCHER -> "open the app switcher and hand back to TalkBack"
            ParsedCommand.Kind.LAUNCH_APP -> "launch ${command.argument.ifBlank { raw }}"
            ParsedCommand.Kind.LAUNCH_GEMINI -> "launch Gemini"
            ParsedCommand.Kind.LAUNCH_CHATGPT -> "launch ChatGPT"
            ParsedCommand.Kind.ACROBAT, ParsedCommand.Kind.ACROBAT_JUMP -> "move accessibility focus with an acrobat jump"
            ParsedCommand.Kind.TAP -> "move to ${command.argument}"
            ParsedCommand.Kind.NEW_CONTACT -> "open the new contact screen and hand back to TalkBack"
            ParsedCommand.Kind.SELECT_TEXT -> "help you find text to select with TalkBack"
            ParsedCommand.Kind.TAKE_NOTE -> "take a deliberate note"
            ParsedCommand.Kind.VOICE_MEMO -> "take a voice memo"
            ParsedCommand.Kind.FOLLOW_LINK -> "follow the link you asked for"
            ParsedCommand.Kind.TALKBACK_BACK -> "move focus to your saved start point"
            ParsedCommand.Kind.YOUTUBE_SEARCH, ParsedCommand.Kind.YOUTUBE_LINK -> "open YouTube by link"
            ParsedCommand.Kind.FILL_FORM -> "fill known non-secret fields"
            ParsedCommand.Kind.CHOOSE_THIS -> "open the current research choice"
            else -> "do that action"
        }
        store.setPending(PendingAdvice(command.kind.name, command.argument.ifBlank { raw }, "", action))
        say(PhoneAdvisor.advise(action, screen, options))
    }

    private fun executePending(pending: PendingAdvice, service: WatsonAccessibilityService?) {
        store.setPending(null)
        when (pending.kind) {
            "open-research", "research-brief" -> {
                val session = store.activeSession()
                if (session != null) beginLoop(session.items, pending.argument, service)
                else say("I have no research choice ready to open.")
            }
            "play-item" -> {
                if (pending.url.isNotBlank()) openUrl(pending.url, "Opening ${pending.title}.")
                else say("I have no address to open.")
            }
            ParsedCommand.Kind.APP_SWITCHER.name -> {
                if (service == null) say(needService())
                else if (service.openRecents()) say("App switcher. TalkBack can take it from here.")
                else say("Android refused the app switcher action.")
            }
            ParsedCommand.Kind.LAUNCH_APP.name -> say(AppLaunch.launchByName(context, pending.argument) + " TalkBack can take it from here.")
            ParsedCommand.Kind.LAUNCH_GEMINI.name -> say(AppLaunch.launchByName(context, "gemini") + " TalkBack can take it from here.")
            ParsedCommand.Kind.LAUNCH_CHATGPT.name -> say(AppLaunch.launchByName(context, "chatgpt") + " TalkBack can take it from here.")
            ParsedCommand.Kind.ACROBAT.name -> {
                store.update { it.copy(acrobat = true) }
                say("Acrobat mode. TalkBack can stay on. I will not switch TalkBack off.")
            }
            ParsedCommand.Kind.ACROBAT_JUMP.name -> {
                if (service == null) say(needService())
                else say(service.acrobatJump(pending.argument, sandbox()) + " TalkBack can take it from here.")
            }
            ParsedCommand.Kind.TAP.name -> {
                if (service == null) say(needService())
                else say(service.tapNamed(pending.argument, sandbox()) + " TalkBack can take it from here.")
            }
            ParsedCommand.Kind.NEW_CONTACT.name -> openNewContact(service)
            ParsedCommand.Kind.SELECT_TEXT.name -> {
                if (service == null) say(needService())
                else say(service.selectAdvice(pending.argument))
            }
            ParsedCommand.Kind.TAKE_NOTE.name -> {
                if (pending.argument == "here" || pending.argument.startsWith("here ")) {
                    val body = pending.argument.removePrefix("here").trim()
                    if (body.isBlank()) {
                        noteCapture = true
                        say("Taking a note here, against ${currentPlace(service)}. Speak, then say stop dictating.")
                    } else {
                        saveNoteHere(body, service, speakNow = true)
                    }
                } else if (pending.argument.isNotBlank() && pending.argument != "take a note") {
                    store.addNote(pending.argument)
                    say("Note saved.")
                } else {
                    noteCapture = true
                    say("Taking a note. Speak, then say stop dictating.")
                }
            }
            ParsedCommand.Kind.VOICE_MEMO.name -> {
                noteCapture = true
                store.journal("memo", "Voice memo started")
                say("Voice memo. Speak, then say stop dictating.")
            }
            ParsedCommand.Kind.FOLLOW_LINK.name -> followStoredLink(pending.argument)
            ParsedCommand.Kind.TALKBACK_BACK.name -> {
                val point = store.snapshot().startPoint
                if (service == null) say(needService())
                else say(service.focusStart(point))
            }
            ParsedCommand.Kind.YOUTUBE_SEARCH.name -> openUrl(YouTubeLinks.searchUrl(pending.argument), "Opening a YouTube search by link.")
            ParsedCommand.Kind.YOUTUBE_LINK.name -> openUrl(pending.argument, "Opening that YouTube link.")
            ParsedCommand.Kind.FILL_FORM.name -> say("Say fill the form again if you still want me to fill known fields. I will not fill passwords.")
            ParsedCommand.Kind.CHOOSE_THIS.name -> chooseCurrent()
            else -> say("I could not carry out that waiting action.")
        }
    }

    private fun openNewContact(service: WatsonAccessibilityService?) {
        try {
            val intent = Intent(Intent.ACTION_INSERT).setType(ContactsContract.Contacts.CONTENT_TYPE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            store.update { it.copy(startPoint = "new contact", startPackage = "contacts") }
            main.postDelayed({
                val focused = WatsonAccessibilityService.instance?.focusStart("name")
                    ?: "The contact screen should be open."
                say("$focused TalkBack can take it from here. I will not switch TalkBack off.")
            }, 1600)
        } catch (_: Exception) {
            say("I could not open the new contact screen.")
        }
    }

    private fun followStoredLink(argument: String) {
        val links = store.snapshot().pageLinks
        val hit = links.firstOrNull { argument.isBlank() || it.title.contains(argument, true) } ?: links.firstOrNull()
        if (hit == null || hit.url.isBlank()) say("I have no page link ready to follow. Open a website first, then say follow this link.")
        else {
            openUrl(hit.url, "Following ${hit.title}.")
            store.update { it.copy(lastOpenedUrl = hit.url, startPoint = hit.title) }
        }
    }

    private fun scanChessDiagram(raw: String, service: WatsonAccessibilityService?) {
        background {
            val url = Regex("""https?://\S+""").find(raw)?.value
                ?: store.snapshot().lastOpenedUrl.ifBlank { service?.guessUrl().orEmpty() }
            val pageText = when {
                url.startsWith("http") && NetworkCheck.online(context) -> {
                    val html = uk.pixelinteractor.app.reading.ReadingCore.fetchHtml(url)
                    if (html.first) html.second else service?.visibleText().orEmpty()
                }
                else -> service?.visibleText().orEmpty()
            }
            val fen = uk.pixelinteractor.app.chess.ChessDiagram.findFen(pageText)
            main.post {
                if (fen == null) {
                    say("I scanned the website text for a chessboard diagram. I did not find a FEN diagram. I do not read chessboards from photos.")
                } else {
                    val commentary = !raw.contains("without commentary")
                    say(uk.pixelinteractor.app.chess.ChessDiagram.walk(fen, commentary))
                }
            }
        }
    }

    private fun handleCollectedList(text: String): Boolean {
        if (collectedItems.isEmpty()) return false
        val value = text.lowercase().trim()
        when {
            value.contains("more websites") -> {
                val (spoken, next) = uk.pixelinteractor.app.research.ResearchBrief.page(collectedItems, "websites", pageOffsets["websites"] ?: 0)
                pageOffsets["websites"] = next
                say(spoken)
                return true
            }
            value.contains("more audio") -> {
                val (spoken, next) = uk.pixelinteractor.app.research.ResearchBrief.page(collectedItems, "audio", pageOffsets["audio"] ?: 0)
                pageOffsets["audio"] = next
                say(spoken)
                return true
            }
            value.contains("more video") -> {
                val (spoken, next) = uk.pixelinteractor.app.research.ResearchBrief.page(collectedItems, "video", pageOffsets["video"] ?: 0)
                pageOffsets["video"] = next
                say(spoken)
                return true
            }
            value.contains("read all") -> {
                say(uk.pixelinteractor.app.research.ResearchBrief.readAll(collectedItems))
                return true
            }
        }
        val applied = uk.pixelinteractor.app.research.ResearchBrief.applyListCommand(collectedItems, value, keptItems) ?: return false
        collectedItems = applied.first
        if (value.contains("only ") || value.contains("drop") || value.contains("sort")) {
            keptItems.clear()
            showShortlist(collectedItems, !sandbox())
        }
        say(applied.second)
        return true
    }

    private fun restoreWikiHandoff() {
        if (uk.pixelinteractor.app.research.SessionHandoff.current.active) return
        val raw = store.snapshot().wikiHandoff
        if (raw.isNotBlank()) uk.pixelinteractor.app.research.SessionHandoff.load(raw)
    }

    private fun persistWikiHandoff() {
        store.update { it.copy(wikiHandoff = uk.pixelinteractor.app.research.SessionHandoff.encode()) }
    }

    private fun saveYoutubePosition() {
        val seconds = uk.pixelinteractor.app.WatsonSession.playbackSeconds?.invoke()
            ?: uk.pixelinteractor.app.research.YoutubeHandoff.current.seconds
        uk.pixelinteractor.app.research.YoutubeHandoff.savePosition(seconds)
        persistYoutubeHandoff()
    }

    private fun startWikipedia(topic: String, fallbackWeb: Boolean = false) {
        saveYoutubePosition()
        if (topic.isBlank() || uk.pixelinteractor.app.research.RequestCleaner.isWikiHome(topic)) {
            awaitingWikiTopic = true
            openEmbeddedOrUrl(uk.pixelinteractor.app.research.WikipediaReader.HOME, "Wikipedia")
            say("Wikipedia is open. What topic do you want to read?")
            return
        }
        val parsed = uk.pixelinteractor.app.research.CurationEngine.parse(topic)
        if (parsed.parseError.isNotBlank()) {
            say(parsed.parseError)
            return
        }
        val clean = uk.pixelinteractor.app.research.RequestCleaner.tidyQuery(
            uk.pixelinteractor.app.research.RequestCleaner.wikiQuery(parsed.query.ifBlank { topic })
        )
        if (clean.isBlank()) {
            awaitingSearchTopic = true
            say(HeardRoute.askTopicSpoken())
            return
        }
        lastFilters = parsed
        say("Searching Wikipedia for $clean.")
        background {
            var usedQuery = clean
            var candidates = uk.pixelinteractor.app.research.WikipediaReader.searchCandidates(clean)
            var keywordRetry = false
            if (candidates.isEmpty()) {
                val keywords = uk.pixelinteractor.app.research.RequestCleaner.keywords(clean)
                if (keywords.isNotBlank() && !keywords.equals(clean, ignoreCase = true)) {
                    keywordRetry = true
                    usedQuery = keywords
                    candidates = uk.pixelinteractor.app.research.WikipediaReader.searchCandidates(keywords)
                }
            }
            val pool = candidates.map {
                uk.pixelinteractor.app.research.CurationEngine.Item(it.title, it.snippet, it.url, source = "wikipedia")
            }
            lastFullItems = pool
            val curated = uk.pixelinteractor.app.research.CurationEngine.apply(pool, parsed, ruleBook)
            main.post {
                if (candidates.isEmpty()) {
                    if (fallbackWeb) {
                        val retryNote = if (keywordRetry) {
                            "Wikipedia had nothing for $clean, including the keywords $usedQuery. "
                        } else {
                            "Wikipedia had nothing for $clean. "
                        }
                        say("${retryNote}Searching the web for $clean.")
                        startWebSearch(rebuildFiltered(clean, parsed))
                        return@post
                    }
                    markStuck(clean, "wikipedia", parsed, "Wikipedia search", "the Wikipedia search returned no results", "wikipedia-search")
                    val retryNote = if (keywordRetry) " I also tried the keywords $usedQuery." else ""
                    say("I am stuck. The Wikipedia search for $clean returned no results.$retryNote")
                    return@post
                }
                if (curated.items.isEmpty()) {
                    markStuck(clean, "wikipedia", parsed, "Wikipedia search", curated.spokenEmpty, "wikipedia-search")
                    say(curated.spokenEmpty)
                    return@post
                }
                wikiCandidates = curated.items.take(5).map {
                    uk.pixelinteractor.app.research.WikipediaReader.Candidate(it.title, it.snippet, it.url)
                }
                activeListKind = "wikipedia"
                lastPickIndex = 0
                showShortlist(
                    wikiCandidates.map { ShortItem(it.title, it.snippet, it.url, "wikipedia") },
                    !sandbox()
                )
                val retryNote = if (keywordRetry) "Wikipedia had nothing for the full wording, so I tried the keywords $usedQuery. " else ""
                say("$retryNote${uk.pixelinteractor.app.research.WikipediaReader.spokenCandidates(wikiCandidates)} ${curated.report}")
            }
        }
    }

    private fun rebuildFiltered(
        query: String,
        parsed: uk.pixelinteractor.app.research.CurationEngine.Filters
    ): String {
        return buildString {
            append(query)
            if (parsed.mustInclude.isNotEmpty()) append(" must include ${parsed.mustInclude.joinToString(" and ")}")
            if (parsed.mustExclude.isNotEmpty()) append(" must not include ${parsed.mustExclude.joinToString(" and ")}")
            if (parsed.highQuality) append(" high quality")
        }
    }

    private fun openWikiCandidate(index: Int) {
        val candidate = wikiCandidates.getOrNull(index) ?: return
        lastPickIndex = index
        say("Opening ${candidate.title}.")
        background {
            val article = uk.pixelinteractor.app.research.WikipediaReader.lookup(candidate.title)
            main.post {
                if (article == null) {
                    say("I could not read ${candidate.title}.")
                    return@post
                }
                uk.pixelinteractor.app.research.SessionHandoff.saveArticle(article)
                persistWikiHandoff()
                openEmbeddedOrUrl(article.url, article.title)
                say("${article.title}. ${article.summary} Say read more, next section, previous section, or save this section.")
            }
        }
    }

    private fun previousArticleSection() {
        val current = uk.pixelinteractor.app.research.SessionHandoff.previous()
        persistWikiHandoff()
        say(current.currentSection().ifBlank { "That is the start of ${current.title}." })
    }

    private fun readMoreArticle() {
        val before = uk.pixelinteractor.app.research.SessionHandoff.current
        if (!before.active) {
            say("No Wikipedia article is open.")
            return
        }
        val next = uk.pixelinteractor.app.research.SessionHandoff.advance()
        persistWikiHandoff()
        val section = next.currentSection()
        if (section.isBlank() || next.index == before.index && before.index >= before.sections.lastIndex) {
            say("That is the end of ${next.title}.")
        } else {
            say(section)
        }
    }

    private fun searchYoutubeList(spokenTopic: String) {
        restoreWikiHandoff()
        val parsed = uk.pixelinteractor.app.research.CurationEngine.parse(spokenTopic)
        if (parsed.parseError.isNotBlank()) {
            say(parsed.parseError)
            return
        }
        lastFilters = parsed
        val query = uk.pixelinteractor.app.research.RequestCleaner.tidyQuery(
            uk.pixelinteractor.app.research.RequestCleaner.youtubeQuery(parsed.query.ifBlank { spokenTopic })
        )
        if (query.isBlank()) {
            awaitingYoutubeTopic = true
            awaitingSearchTopic = true
            say("What should I search for on YouTube?")
            return
        }
        val article = uk.pixelinteractor.app.research.SessionHandoff.current
        if (article.active) {
            uk.pixelinteractor.app.research.SessionHandoff.markYoutubeHandoff()
            persistWikiHandoff()
        }
        say("Searching YouTube for $query.")
        background {
            val hits = uk.pixelinteractor.app.research.YoutubeSearch.search(query)
            val pool = hits.map {
                uk.pixelinteractor.app.research.CurationEngine.Item(it.title, it.views, it.watchUrl(), it.channel, it.duration, "youtube")
            }
            lastFullItems = pool
            val curated = uk.pixelinteractor.app.research.CurationEngine.apply(pool, parsed, ruleBook)
            val kept = curated.items.mapNotNull { item -> hits.firstOrNull { it.watchUrl() == item.url } }.take(5)
            main.post {
                if (hits.isEmpty()) {
                    val saved = if (article.active) "Saved your place in ${article.title}. " else ""
                    markStuck(query, "youtube", parsed, "YouTube search", "YouTube returned no list, or blocked the fetch", "youtube-search")
                    say("${saved}I am stuck. YouTube returned no list, or blocked the fetch. Opening YouTube search directly.")
                    openEmbeddedOrUrl(YouTubeLinks.searchUrl(query), "YouTube search")
                    return@post
                }
                if (kept.isEmpty()) {
                    markStuck(query, "youtube", parsed, "YouTube search", curated.spokenEmpty, "youtube-search")
                    say(curated.spokenEmpty)
                    return@post
                }
                uk.pixelinteractor.app.research.YoutubeHandoff.saveList(query, kept)
                persistYoutubeHandoff()
                activeListKind = "youtube"
                lastPickIndex = 0
                showShortlist(kept.map { ShortItem(it.title, it.channel, it.watchUrl(), "youtube") }, !sandbox())
                val saved = if (article.active) "Saved your place in ${article.title}. " else ""
                say("$saved${uk.pixelinteractor.app.research.YoutubeSearch.spokenList(kept)} ${curated.report}")
            }
        }
    }

    private fun playYoutubeHit(index: Int) {
        val hit = uk.pixelinteractor.app.research.YoutubeHandoff.current.results.getOrNull(index) ?: return
        lastPickIndex = index
        uk.pixelinteractor.app.research.YoutubeHandoff.play(hit, 0)
        persistYoutubeHandoff()
        val play = uk.pixelinteractor.app.WatsonSession.playYoutube
        if (play != null) play(hit.id, 0) else openUrl(hit.watchUrl(), "Opening ${hit.title}.")
        say("Playing ${hit.title}. Say back to the article to return to Wikipedia.")
    }

    private fun resumeYoutube() {
        restoreYoutubeHandoff()
        val state = uk.pixelinteractor.app.research.YoutubeHandoff.current
        if (state.videoId.isBlank()) {
            say("I have no YouTube video saved to resume.")
            return
        }
        val start = uk.pixelinteractor.app.research.YoutubeHandoff.resumeStart()
        val play = uk.pixelinteractor.app.WatsonSession.playYoutube
        if (play != null) play(state.videoId, start) else openUrl("https://www.youtube.com/watch?v=${state.videoId}", "Opening ${state.title}.")
        say("Resuming ${state.title} from $start seconds.")
    }

    private fun restoreYoutubeHandoff() {
        if (uk.pixelinteractor.app.research.YoutubeHandoff.current.active) return
        val raw = store.snapshot().youtubeHandoff
        if (raw.isNotBlank()) uk.pixelinteractor.app.research.YoutubeHandoff.load(raw)
    }

    private fun persistYoutubeHandoff() {
        store.update { it.copy(youtubeHandoff = uk.pixelinteractor.app.research.YoutubeHandoff.encode()) }
    }

    private fun handleResultPick(text: String): Boolean {
        if (text.equals("next", true) && playlistQueue.isNotEmpty()) {
            val next = (lastPickIndex + 1).coerceAtMost(playlistQueue.lastIndex)
            playPlaylistItem(next)
            return true
        }
        val size = when (activeListKind) {
            "youtube", "playlist" -> if (activeListKind == "playlist") playlistQueue.size else uk.pixelinteractor.app.research.YoutubeHandoff.current.results.size
            "web" -> webHits.size
            "references" -> refHits.size
            else -> wikiCandidates.size
        }
        if (size == 0) {
            val youtubeSize = uk.pixelinteractor.app.research.YoutubeHandoff.current.results.size
            val wikiSize = wikiCandidates.size
            if (youtubeSize == 0 && wikiSize == 0) return false
        }
        val resolvedSize = if (size > 0) size else maxOf(
            uk.pixelinteractor.app.research.YoutubeHandoff.current.results.size,
            wikiCandidates.size
        )
        val index = uk.pixelinteractor.app.research.ResultPick.index(text, resolvedSize, lastPickIndex) ?: return false
        when (activeListKind) {
            "youtube" -> playYoutubeHit(index)
            "playlist" -> playPlaylistItem(index)
            "web" -> openWebHit(index)
            "references" -> openReference(index)
            else -> if (wikiCandidates.isNotEmpty()) openWikiCandidate(index) else playYoutubeHit(index)
        }
        return true
    }

    private fun handleBookCommand(text: String): Boolean {
        val value = text.lowercase().trim()
        val article = uk.pixelinteractor.app.research.SessionHandoff.current
        return when {
            value in setOf("save this section", "save this part", "save that") -> {
                when {
                    article.active -> {
                        val count = wikiBook.append(article.title, "Section ${article.index + 1}", article.currentSection(), article.url)
                        say("Saved this section. Your book now has $count ${if (count == 1) "entry" else "entries"}.")
                    }
                    currentPageText.isNotBlank() -> {
                        val count = wikiBook.append(currentPageTitle.ifBlank { "Saved page" }, "Section", currentPageText.take(1200), currentPageUrl)
                        say("Saved this section. Your book now has $count ${if (count == 1) "entry" else "entries"}.")
                    }
                    else -> say("Nothing is open to save.")
                }
                true
            }
            value == "save the whole article" -> {
                when {
                    article.active -> {
                        val count = wikiBook.append(article.title, "Whole article", article.sections.joinToString("\n\n"), article.url)
                        say("Saved the whole article. Your book now has $count ${if (count == 1) "entry" else "entries"}.")
                    }
                    currentPageText.isNotBlank() -> {
                        val count = wikiBook.append(currentPageTitle.ifBlank { "Saved page" }, "Whole page", currentPageText, currentPageUrl)
                        say("Saved the whole article. Your book now has $count ${if (count == 1) "entry" else "entries"}.")
                    }
                    else -> say("Nothing is open to save.")
                }
                true
            }
            value in setOf("read my book", "what's in my book", "whats in my book") -> {
                say(wikiBook.readAloud())
                true
            }
            else -> false
        }
    }

    private fun handleRuleCommand(text: String): Boolean {
        val value = text.lowercase().trim()
        return when {
            value == "trust this site" || value == "trust this website" ||
                (value.startsWith("trust ") && looksLikeTrustTarget(value.removePrefix("trust ").trim())) -> {
                val domain = currentDomain().ifBlank { value.removePrefix("trust ").removePrefix("this site").removePrefix("this website").trim() }
                if (domain.isBlank()) say("Open a site first, then say trust this site.")
                else {
                    ruleBook.trust(domain)
                    say("Trusted $domain.")
                }
                true
            }
            value == "avoid this site" || value == "avoid this website" ||
                (value.startsWith("avoid ") && looksLikeTrustTarget(value.removePrefix("avoid ").trim())) -> {
                val domain = currentDomain().ifBlank { value.removePrefix("avoid ").removePrefix("this site").removePrefix("this website").trim() }
                if (domain.isBlank()) say("Open a site first, then say avoid this site.")
                else {
                    ruleBook.avoid(domain)
                    say("Avoiding $domain.")
                }
                true
            }
            else -> false
        }
    }

    fun listIsActive(): Boolean {
        return wikiCandidates.isNotEmpty() ||
            webHits.isNotEmpty() ||
            refHits.isNotEmpty() ||
            playlistQueue.isNotEmpty() ||
            uk.pixelinteractor.app.research.YoutubeHandoff.current.results.isNotEmpty()
    }

    private fun listSize(): Int {
        return when (activeListKind) {
            "youtube" -> uk.pixelinteractor.app.research.YoutubeHandoff.current.results.size
            "playlist" -> playlistQueue.size
            "web" -> webHits.size
            "references" -> refHits.size
            else -> when {
                wikiCandidates.isNotEmpty() -> wikiCandidates.size
                uk.pixelinteractor.app.research.YoutubeHandoff.current.results.isNotEmpty() ->
                    uk.pixelinteractor.app.research.YoutubeHandoff.current.results.size
                else -> 0
            }
        }
    }

    private fun applyHeardRoute(text: String): Boolean {
        val decision = HeardEntry.route(
            text,
            HeardRoute.State(
                listActive = listIsActive(),
                listSize = listSize(),
                awaitingTopic = awaitingSearchTopic || awaitingWikiTopic,
                awaitingYoutube = awaitingYoutubeTopic
            )
        )
        return when (decision.action) {
            HeardRoute.Action.WIKI_HOME -> {
                startWikipedia("")
                true
            }
            HeardRoute.Action.WIKI_SEARCH -> {
                startWikipedia(text, fallbackWeb = false)
                true
            }
            HeardRoute.Action.YOUTUBE_SEARCH -> {
                searchYoutubeList(text)
                true
            }
            HeardRoute.Action.YOUTUBE_ASK -> {
                awaitingYoutubeTopic = true
                awaitingSearchTopic = true
                say("What should I search for on YouTube?")
                true
            }
            HeardRoute.Action.WEB_SEARCH -> {
                startWebSearch(text)
                true
            }
            HeardRoute.Action.EXPLORE -> {
                startWikipedia(text, fallbackWeb = true)
                true
            }
            HeardRoute.Action.ASK_TOPIC -> {
                awaitingSearchTopic = true
                say(HeardRoute.askTopicSpoken())
                true
            }
            HeardRoute.Action.RESULT_PICK -> handleResultPick(text)
            HeardRoute.Action.CURATION_FOLLOW_UP -> handleCurationFollowUp(text)
            HeardRoute.Action.UNHANDLED, HeardRoute.Action.CONTROL -> false
        }
    }

    private fun looksLikeTrustTarget(value: String): Boolean {
        return value.contains('.') || value in setOf("this site", "this website", "this page")
    }

    private fun handleCurationFollowUp(text: String): Boolean {
        if (!listIsActive()) return false
        if (text.equals("skip this", true) || text.equals("skip", true)) return false
        val follow = uk.pixelinteractor.app.research.CurationEngine.followUp(text) ?: return false
        if (text.equals("loosen filter", true) || text.equals("loosen the filter", true)) {
            say("The filters stay in force. I will not loosen them unless you give a new search.")
            return true
        }
        if (follow.parseError.isNotBlank()) {
            say(follow.parseError)
            return true
        }
        lastFilters = lastFilters.copy(
            mustInclude = (lastFilters.mustInclude + follow.mustInclude).distinct(),
            mustExclude = (lastFilters.mustExclude + follow.mustExclude).distinct(),
            highQuality = lastFilters.highQuality || follow.highQuality
        )
        ruleBook.rememberFilters(follow.mustInclude, follow.mustExclude)
        speakCurated(lastFullItems, lastFilters)
        return true
    }

    private fun speakCurated(
        pool: List<uk.pixelinteractor.app.research.CurationEngine.Item>,
        filters: uk.pixelinteractor.app.research.CurationEngine.Filters
    ) {
        if (pool.isEmpty()) {
            say("There is no current list to filter.")
            return
        }
        val curated = uk.pixelinteractor.app.research.CurationEngine.apply(pool, filters, ruleBook)
        if (curated.items.isEmpty()) {
            say(curated.spokenEmpty)
            return
        }
        when (activeListKind) {
            "youtube" -> {
                val hits = curated.items.map {
                    uk.pixelinteractor.app.research.YoutubeSearch.Hit(
                        it.url.substringAfter("v=").take(11),
                        it.title,
                        it.channel,
                        it.duration,
                        it.snippet
                    )
                }
                uk.pixelinteractor.app.research.YoutubeHandoff.saveList(filters.query, hits)
                persistYoutubeHandoff()
                say(uk.pixelinteractor.app.research.YoutubeSearch.spokenList(hits))
            }
            "web" -> {
                webHits = curated.items.map { uk.pixelinteractor.app.research.WebSearch.Hit(it.title, it.url, it.snippet) }
                say(webHits.take(5).mapIndexed { i, hit -> "${i + 1}. ${hit.title}" }.joinToString(". ") + ". Say a number to open it.")
            }
            else -> {
                wikiCandidates = curated.items.take(5).map {
                    uk.pixelinteractor.app.research.WikipediaReader.Candidate(it.title, it.snippet, it.url)
                }
                say(uk.pixelinteractor.app.research.WikipediaReader.spokenCandidates(wikiCandidates))
            }
        }
        showShortlist(curated.items.map { ShortItem(it.title, it.snippet, it.url, it.source) }, !sandbox())
    }

    private fun handleSourcesCommand(text: String): Boolean {
        val value = text.lowercase().trim()
        if (value !in setOf("references", "external links", "show sources")) return false
        val article = uk.pixelinteractor.app.research.SessionHandoff.current
        if (!article.active) {
            say("Open a Wikipedia article first, then say references.")
            return true
        }
        say("Looking up sources for ${article.title}.")
        background {
            val links = uk.pixelinteractor.app.research.WikipediaReader.externalLinks(article.title)
            val pool = links.map {
                uk.pixelinteractor.app.research.CurationEngine.Item(it.title, it.snippet, it.url, source = "reference")
            }
            lastFullItems = pool
            val curated = uk.pixelinteractor.app.research.CurationEngine.apply(
                pool,
                uk.pixelinteractor.app.research.CurationEngine.Filters(article.title),
                ruleBook
            )
            main.post {
                if (curated.items.isEmpty()) {
                    say(curated.spokenEmpty.ifBlank { "I could not find external links for ${article.title}." })
                    return@post
                }
                refHits = curated.items.take(5).map {
                    uk.pixelinteractor.app.research.WikipediaReader.Candidate(it.title, it.snippet, it.url)
                }
                activeListKind = "references"
                lastPickIndex = 0
                showShortlist(refHits.map { ShortItem(it.title, it.url, it.url, "reference") }, !sandbox())
                say(refHits.take(5).mapIndexed { i, hit -> "${i + 1}. ${hit.title}" }.joinToString(". ") + ". Say a number to open it.")
            }
        }
        return true
    }

    private fun startWebSearch(rawQuery: String) {
        val parsed = uk.pixelinteractor.app.research.CurationEngine.parse(rawQuery)
        if (parsed.parseError.isNotBlank()) {
            say(parsed.parseError)
            return
        }
        lastFilters = parsed
        val query = uk.pixelinteractor.app.research.RequestCleaner.tidyQuery(parsed.query.ifBlank { rawQuery })
        say("Searching the web for $query.")
        background {
            val hits = uk.pixelinteractor.app.research.WebSearch.search(query)
            val pool = hits.map {
                uk.pixelinteractor.app.research.CurationEngine.Item(it.title, it.snippet, it.url, source = "web")
            }
            lastFullItems = pool
            val curated = uk.pixelinteractor.app.research.CurationEngine.apply(pool, parsed, ruleBook)
            main.post {
                if (hits.isEmpty()) {
                    markStuck(query, "web", parsed, "web search", "the web search returned no list or was blocked", "web-search")
                    say("I am stuck. The web search returned no list or was blocked. Opening the search page.")
                    openEmbeddedOrUrl(uk.pixelinteractor.app.research.WebSearch.searchUrl(query), "Web search")
                    return@post
                }
                if (curated.items.isEmpty()) {
                    markStuck(query, "web", parsed, "web search", curated.spokenEmpty, "web-search")
                    say(curated.spokenEmpty)
                    return@post
                }
                webHits = curated.items.take(5).map { uk.pixelinteractor.app.research.WebSearch.Hit(it.title, it.url, it.snippet) }
                activeListKind = "web"
                lastPickIndex = 0
                showShortlist(webHits.map { ShortItem(it.title, it.snippet, it.url, "web") }, !sandbox())
                say(webHits.take(5).mapIndexed { i, hit -> "${i + 1}. ${hit.title}" }.joinToString(". ") + ". Say a number to open it. ${curated.report}")
            }
        }
    }

    private fun openWebHit(index: Int) {
        val hit = webHits.getOrNull(index) ?: return
        lastPickIndex = index
        openAndReadPage(hit.title, hit.url)
    }

    private fun openReference(index: Int) {
        val hit = refHits.getOrNull(index) ?: return
        lastPickIndex = index
        openAndReadPage(hit.title, hit.url)
    }

    private fun openAndReadPage(title: String, url: String) {
        openEmbeddedOrUrl(url, title)
        background {
            val page = PageFetch.get(url)
            val article = if (page.ok) PageFetch.extractArticle(page.text, url) else null
            val text = article?.text?.ifBlank { page.text }.orEmpty()
            main.post {
                currentPageTitle = title
                currentPageUrl = url
                currentPageText = text
                if (text.isBlank()) say("Opened $title. I could not read the page text yet.")
                else say("$title. ${text.take(700)}")
            }
        }
    }

    private fun handlePlaylistCommand(text: String): Boolean {
        val value = text.trim()
        val lower = value.lowercase()
        val create = Regex("""(?i)^create a new playlist called (.+)$""").find(value)
        if (create != null) {
            val name = create.groupValues[1].trim()
            val (playlist, created) = playlists.create(name)
            say(if (created) "Created ${playlist.name}." else "${playlist.name} already exists.")
            return true
        }
        val add = Regex("""(?i)^(?:add this to|put this in|add this to the) (.+)$""").find(value)
        if (add != null) {
            val name = add.groupValues[1].trim()
            val item = currentSavableItem()
            if (item == null) {
                say("Nothing is selected to add.")
                return true
            }
            val (playlist, created) = playlists.add(name, item)
            say(
                if (created) "Created ${playlist.name} and added ${item.title}."
                else "Added ${item.title} to ${playlist.name}, now ${playlist.items.size} items."
            )
            return true
        }
        if (lower == "list my playlists") {
            say(playlists.listSpoken())
            return true
        }
        val play = Regex("""(?i)^(?:play|open) my (.+) playlist$""").find(value)
        if (play != null) {
            val name = play.groupValues[1].trim()
            val playlist = playlists.find(name)
            if (playlist == null || playlist.items.isEmpty()) {
                say("I could not find a playlist called $name.")
                return true
            }
            playlistQueue = playlist.items
            activeListKind = "playlist"
            lastPickIndex = 0
            showShortlist(playlist.items.map { ShortItem(it.title, it.source, it.url, it.source) }, !sandbox())
            say("${playlist.name} has ${playlist.items.size} items. Starting item 1.")
            playPlaylistItem(0)
            return true
        }
        return false
    }

    private fun playPlaylistItem(index: Int) {
        val item = playlistQueue.getOrNull(index) ?: return
        lastPickIndex = index
        val videoId = YouTubeLinks.videoUrl(item.url)?.substringAfter("v=")
        if (!videoId.isNullOrBlank() && videoId.length == 11) {
            val play = uk.pixelinteractor.app.WatsonSession.playYoutube
            if (play != null) play(videoId, 0) else openUrl(item.url, "Opening ${item.title}.")
        } else {
            openAndReadPage(item.title, item.url)
        }
        say("Playing ${item.title}.")
    }

    private fun currentSavableItem(): uk.pixelinteractor.app.research.PlaylistStore.Item? {
        val youtube = uk.pixelinteractor.app.research.YoutubeHandoff.current
        if (youtube.videoId.isNotBlank()) {
            return uk.pixelinteractor.app.research.PlaylistStore.Item(
                youtube.title.ifBlank { youtube.videoId },
                "https://www.youtube.com/watch?v=${youtube.videoId}",
                "youtube"
            )
        }
        val article = uk.pixelinteractor.app.research.SessionHandoff.current
        if (article.active) {
            return uk.pixelinteractor.app.research.PlaylistStore.Item(article.title, article.url, "wikipedia")
        }
        if (currentPageUrl.isNotBlank()) {
            return uk.pixelinteractor.app.research.PlaylistStore.Item(currentPageTitle.ifBlank { currentPageUrl }, currentPageUrl, "web")
        }
        return null
    }

    private fun currentDomain(): String {
        val url = currentPageUrl.ifBlank {
            uk.pixelinteractor.app.research.SessionHandoff.current.url
        }
        return uk.pixelinteractor.app.research.RuleBook.hostOf(url)
    }

    private fun restoreStuckSearch() {
        if (uk.pixelinteractor.app.research.StuckSearch.current.saved) return
        val raw = store.snapshot().stuckSearch
        if (raw.isNotBlank()) uk.pixelinteractor.app.research.StuckSearch.load(raw)
    }

    private fun persistStuckSearch() {
        store.update { it.copy(stuckSearch = uk.pixelinteractor.app.research.StuckSearch.encode()) }
    }

    private fun markStuck(
        question: String,
        kind: String,
        filters: uk.pixelinteractor.app.research.CurationEngine.Filters,
        place: String,
        reason: String,
        attempt: String
    ) {
        uk.pixelinteractor.app.research.StuckSearch.mark(question, kind, filters, place, reason, attempt)
        persistStuckSearch()
    }

    private fun resumeStuckSearch() {
        restoreStuckSearch()
        val state = uk.pixelinteractor.app.research.StuckSearch.current
        if (!state.saved) {
            say("There is no stuck search to come back to.")
            return
        }
        say(uk.pixelinteractor.app.research.StuckSearch.resumeSpoken(state))
        val next = uk.pixelinteractor.app.research.StuckSearch.nextAttempt(state)
        if (next == null) {
            say("I have no different attempt left. The filters stay in force.")
            return
        }
        val rebuilt = buildString {
            append(state.question)
            if (state.mustInclude.isNotEmpty()) append(" must include ${state.mustInclude.joinToString(" and ")}")
            if (state.mustExclude.isNotEmpty()) append(" must not include ${state.mustExclude.joinToString(" and ")}")
            if (state.highQuality) append(" high quality")
        }
        when (next) {
            "youtube-search" -> searchYoutubeList(rebuilt)
            "wikipedia-search" -> startWikipedia(rebuilt)
            else -> startWebSearch(rebuilt)
        }
    }

    private fun returnYoutubeRequest(text: String): Boolean {
        val value = text.lowercase()
        return value in setOf("back to youtube", "back to the video", "resume video")
    }

    private fun returnToArticle() {
        restoreWikiHandoff()
        val article = uk.pixelinteractor.app.research.SessionHandoff.restore()
        if (!article.active) {
            say("I have no Wikipedia article saved to return to.")
            return
        }
        uk.pixelinteractor.app.WatsonSession.hideEmbedded?.invoke()
        openEmbeddedOrUrl(article.url, article.title)
        persistWikiHandoff()
        val section = article.currentSection()
        say("Back to ${article.title}, part ${article.index + 1}. $section Say read more to continue.")
    }

    private fun openEmbeddedOrUrl(url: String, title: String) {
        val embedded = uk.pixelinteractor.app.WatsonSession.openEmbedded
        if (embedded != null) {
            uk.pixelinteractor.app.WatsonSession.embeddedPrompt = ""
            embedded(url, title, "")
        } else {
            openUrl(url, "Opening $title.")
        }
    }

    private fun youtubeLectureRequest(text: String): Boolean {
        val value = text.lowercase()
        return value == "go to youtube" || value.startsWith("find a lecture on youtube") ||
            value.startsWith("youtube lecture") || value.startsWith("hand off to youtube") ||
            value.startsWith("listen to a lecture on youtube")
    }

    private fun youtubeLectureTopic(text: String): String {
        val value = text.lowercase()
        return when {
            value.contains(" about ") -> text.substringAfter(" about ").trim()
            value.contains(" for ") -> text.substringAfter(" for ").trim()
            else -> ""
        }
    }

    private fun returnArticleRequest(text: String): Boolean {
        val value = text.lowercase()
        return value in setOf(
            "back to the article", "back to wikipedia", "return to the article",
            "resume the article", "go back to where we were"
        )
    }

    private fun readMoreRequest(text: String): Boolean {
        val value = text.lowercase()
        return value == "read more" || value == "next section" || value == "keep reading"
    }

    private fun openNamedSite(text: String) {
        val site = uk.pixelinteractor.app.research.NamedSites.match(text) ?: return
        val embedded = uk.pixelinteractor.app.WatsonSession.openEmbedded
        if (embedded != null) {
            uk.pixelinteractor.app.WatsonSession.embeddedPrompt = ""
            embedded(site.url, site.name, "")
            say("Opening ${site.name}.")
        } else {
            openUrl(site.url, "Opening ${site.name}.")
        }
    }

    private fun wantsThinking(text: String): Boolean {
        val value = text.lowercase()
        return value.contains("ask nano") || value.contains("summarise") || value.contains("summarize") ||
            value.contains("think about") || value.contains("curate this") || value.contains("curate the")
    }

    private fun afterSpeech(then: () -> Unit) {
        fun wait() {
            if (tts.speaking) {
                main.postDelayed({ wait() }, 250)
            } else {
                then()
            }
        }
        main.postDelayed({ wait() }, 400)
    }

    private fun background(block: () -> Unit) {
        Thread(block).start()
    }

    private fun needService(): String {
        return "Turn on Watson navigator in accessibility settings. On Android 13 and later, a sideloaded app may need Allow restricted settings first."
    }
}
