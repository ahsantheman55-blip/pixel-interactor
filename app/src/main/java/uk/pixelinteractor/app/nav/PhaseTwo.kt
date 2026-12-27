package uk.pixelinteractor.app.nav

import android.content.Context
import android.os.Handler
import android.os.Looper
import uk.pixelinteractor.app.a11y.WatsonAccessibilityService
import uk.pixelinteractor.app.music.MusicRecommender
import uk.pixelinteractor.app.net.NetworkCheck
import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.research.DayRecall
import uk.pixelinteractor.app.research.GrokClient
import uk.pixelinteractor.app.research.GrokGate
import uk.pixelinteractor.app.research.OfflineJudge
import uk.pixelinteractor.app.store.DayPlan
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
    private val openUrl: (String, String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    var noteCapture: Boolean = false
        private set
    var rulesCapture: Boolean = false
        private set
    private var pendingList = mutableListOf<LinkNote>()
    private var lastTrouble: String = ""
    private var remindedUnsaved: Boolean = false

    fun handle(command: ParsedCommand, raw: String, service: WatsonAccessibilityService?): Boolean {
        if (noteCapture) {
            if (command.kind == ParsedCommand.Kind.STOP_DICTATING || command.kind == ParsedCommand.Kind.GO_TO_SLEEP) {
                noteCapture = false
                say("Note saved.")
            } else {
                store.addNote(raw.ifBlank { command.argument })
                say("Noted. Continue, or say stop dictating.")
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
                if (command.argument.isNotBlank()) {
                    store.addNote(command.argument)
                    say("Note saved.")
                } else {
                    noteCapture = true
                    say("Taking a note. Speak, then say stop dictating.")
                }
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
                val entries = store.journalFor(store.today())
                if (entries.isEmpty()) say("Today's journal is empty so far.")
                else say("Day journal. ${entries.takeLast(12).joinToString(" ") { it.text }}")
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
                say(tts.nextVoice())
                true
            }
            ParsedCommand.Kind.CHOOSE_VOICE -> {
                say(tts.chooseVoice(command.argument))
                true
            }
            ParsedCommand.Kind.SPEECH_FASTER -> {
                say(tts.setRate(true))
                true
            }
            ParsedCommand.Kind.SPEECH_SLOWER -> {
                say(tts.setRate(false))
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
                askGrok(command.argument.ifBlank { raw }.ifBlank { heldRequest() }, force = true)
                true
            }
            ParsedCommand.Kind.SKIP_GROK -> {
                store.setSkipGrokToday(true)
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
                store.journal("research", title)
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
        val reading = store.snapshot()
        if (reading.readingText.isNotBlank()) {
            val paragraphs = paragraphs(reading.readingText)
            val next = (reading.readingIndex + 1).coerceAtMost(paragraphs.lastIndex)
            store.update { it.copy(readingIndex = next) }
            say(paragraphs.getOrElse(next) { "That is the end of this saved text." })
            return true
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
        store.journal("app", pkg)
    }

    private fun startResearch(criteria: String, raw: String) {
        val skip = shouldSkipGrok(raw)
        if (skip) {
            say("You asked me not to ring Grok. I am using the offline fallback.")
            finishLocalResearch(criteria, DayRecall.offlineAnswer(store.snapshot(), store.today(), criteria))
            return
        }
        say("I am ringing Grok for this research, unless you say don't.")
        background {
            val plan = ringGrokForPlan(
                "Make a curated list of varied accessible resources. Mix YouTube videos by link, academic institutions, Project Gutenberg, and specialised material where they fit. Request: $criteria"
            )
            val saved = store.snapshot().items + store.snapshot().downloads
            var items = plan?.items.orEmpty()
            var sourceNote = when {
                plan != null -> "Grok gave a nudge, and I am holding the plan. ${plan.nudge}"
                !store.hasGrokKey() -> "No Grok key is stored. I am using the offline fallback."
                !NetworkCheck.online(context) -> "There is no network, so I cannot ring Grok. I am using the offline fallback."
                else -> "Grok did not return a plan. I am using the offline fallback."
            }
            if (plan == null) {
                sourceNote += " ${DayRecall.offlineAnswer(store.snapshot(), store.today(), criteria)}"
            }
            if (items.isEmpty()) {
                items = OfflineJudge.shortlist(criteria, saved, 8)
            }
            if (NetworkCheck.online(context) && plan == null) {
                val search = PageFetch.searchDuckDuckGo("$criteria accessible screen reader")
                if (search.ok) {
                    val hits = PageFetch.parseSearchHits(search.text, 8).map {
                        ShortItem(it.first, "Found on the web for your criteria. I have not fully read this page yet.", it.second, "web")
                    }
                    if (hits.isNotEmpty()) items = (hits + items).distinctBy { it.title.lowercase() }.take(8)
                }
            }
            if (plan != null) holdPlan(plan, items)
            val session = ResearchSession(
                id = UUID.randomUUID().toString(),
                discipline = plan?.discipline ?: disciplineOf(criteria),
                criteria = plan?.criteria ?: criteria,
                items = items.take(10).ifEmpty {
                    listOf(ShortItem("No strong match", "Save notes as we go, or add a Grok key later.", "", "local"))
                },
                notes = plan?.nudge.orEmpty()
            )
            store.saveSession(session)
            autoSaveCurated(criteria, session.items)
            store.addTrail(criteria)
            store.journal("research", criteria)
            main.post {
                showShortlist(session.items, !sandbox())
                val spoken = session.items.mapIndexed { i, item -> "${i + 1}. ${item.title}. ${item.summary}" }.joinToString(" ")
                val mode = if (sandbox()) "Sandbox mode, so this list is voice only." else "The list is at the top of the Watson screen for TalkBack."
                val held = if (plan != null) " The plan is stored for this project. Say follow the plan, choose this one, or next one." else " Say choose this one, or next one."
                say("$sourceNote $mode $spoken$held The list is saved. You can recall it later by topic.")
            }
        }
    }

    private fun finishLocalResearch(criteria: String, sourceNote: String) {
        background {
            val saved = store.snapshot().items + store.snapshot().downloads
            val items = OfflineJudge.shortlist(criteria, saved, 8)
            val session = ResearchSession(
                id = UUID.randomUUID().toString(),
                discipline = disciplineOf(criteria),
                criteria = criteria,
                items = items
            )
            store.saveSession(session)
            autoSaveCurated(criteria, session.items)
            store.addTrail(criteria)
            main.post {
                showShortlist(session.items, !sandbox())
                val spoken = session.items.mapIndexed { i, item -> "${i + 1}. ${item.title}. ${item.summary}" }.joinToString(" ")
                say("$sourceNote $spoken The list is saved.")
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
            say("You asked me not to ring Grok. I will continue from saved notes.")
            finishLocalResearch(prompt, "Saved notes only.")
            return
        }
        if (!store.hasGrokKey()) {
            say("No Grok key is stored. You can enter one later on the Watson screen. ${DayRecall.offlineAnswer(store.snapshot(), store.today(), prompt)}")
            store.heldPlan()?.let { holdPlan(it, it.items) }
            return
        }
        if (!NetworkCheck.online(context)) {
            say("There is no network, so I cannot ring Grok. ${DayRecall.offlineAnswer(store.snapshot(), store.today(), prompt)}")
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
                    say("Grok did not return a plan. ${OfflineJudge.opinion(prompt)}")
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
                        say("Grok did not return a plan.")
                        openDownloadsFallback()
                    }
                }
            }
        } else {
            val why = when {
                !NetworkCheck.online(context) -> "There is no network, so I cannot ring Grok."
                else -> "No Grok key is stored."
            }
            say("You are in ${store.snapshot().lastPlace.ifBlank { "this research" }}. I kept the journal and position. $why ${DayRecall.offlineAnswer(store.snapshot(), store.today(), raw)}")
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
        if (shouldSkipGrok("")) {
            say("You asked me not to ring Grok. Strategy from the phone: ${KnownIssues.localAdvice(app, labels)}")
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
        if (!shouldSkipGrok(spoken)) {
            say("I am ringing Grok before saving this page.")
            background {
                val plan = ringGrokForPlan("The user wants to download or read this page: $url. Request: $raw")
                main.post {
                    if (plan != null) {
                        holdPlan(plan, plan.items)
                        say(plan.nudge)
                    } else if (!store.hasGrokKey()) {
                        say("No Grok key is stored. I will still save the page.")
                    } else {
                        say("Grok did not return a plan. I will still save the page.")
                    }
                    fetchAndRead(url)
                }
            }
            return
        }
        say("Saving the page for offline reading.")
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
        if (shouldSkipGrok(raw)) {
            openHeldUrl(YouTubeLinks.searchUrl(query), "Opening a YouTube search by link.")
            return
        }
        say("I am ringing Grok for this YouTube search.")
        background {
            val plan = ringGrokForPlan("YouTube search by link only, no button pressing and no watch history: $query")
            main.post {
                if (plan != null) {
                    holdPlan(plan, plan.items)
                    say(plan.nudge)
                } else if (!store.hasGrokKey()) {
                    say("No Grok key is stored. I will open the YouTube search from your words.")
                } else if (!NetworkCheck.online(context)) {
                    say("There is no network, so I cannot ring Grok. I will open the YouTube search from your words.")
                }
                openHeldUrl(YouTubeLinks.searchUrl(query), "Opening a YouTube search by link.")
            }
        }
    }

    private fun youtubeLinkWithPlan(raw: String, spoken: String) {
        if (shouldSkipGrok(spoken)) {
            openYoutubeDirect(raw)
            return
        }
        say("I am ringing Grok before opening YouTube.")
        background {
            val plan = ringGrokForPlan("Open this YouTube request by link only. Do not claim watch history: $raw")
            main.post {
                if (plan != null) {
                    holdPlan(plan, plan.items)
                    say(plan.nudge)
                } else if (!store.hasGrokKey()) {
                    say("No Grok key is stored. I will open the link from your words.")
                } else if (!NetworkCheck.online(context)) {
                    say("There is no network, so I cannot ring Grok.")
                }
                openYoutubeDirect(raw)
            }
        }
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
            limit = 20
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
        store.update { it.copy(readingTitle = title, readingText = text, readingIndex = 0, lastPlace = title) }
        val first = paragraphs(text).firstOrNull() ?: text.take(300)
        say("Reading $title. $first Say next one to continue, or save this position.")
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

    private fun background(block: () -> Unit) {
        Thread(block).start()
    }

    private fun needService(): String {
        return "Turn on Watson navigator in accessibility settings. On Android 13 and later, a sideloaded app may need Allow restricted settings first."
    }
}
