package uk.pixelinteractor.app.talk

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import uk.pixelinteractor.app.research.CurationEngine
import uk.pixelinteractor.app.research.NamedSites
import uk.pixelinteractor.app.research.RequestCleaner
import uk.pixelinteractor.app.research.RuleBook
import java.net.URI

class TalkController(
    private val context: Context,
    private val driver: PageDriver,
    private val notes: TalkNotes,
    private val rules: RuleBook,
    private val speak: (String) -> Unit,
    private val stopSpeech: () -> Unit,
    private val background: ((() -> Unit) -> Unit),
    private val openAlexKey: () -> String = { "" },
    private val onBusy: (Boolean) -> Unit = {}
) {
    private val main = Handler(Looper.getMainLooper())
    private var results: List<ResearchSearch.Hit> = emptyList()
    private var links: List<PageDriver.Link> = emptyList()
    private var headings: List<String> = emptyList()
    private var linkOffset = 0
    private var lastChunkStart = 0
    private var lastChunkEnd = 0
    private var lastChunk = ""
    private var listMode = ""
    private var pageText = ""
    private var pageTitle = ""
    private var pageUrl = ""
    private var pendingSerpQuery = ""
    private var pendingSerpWebOnly = false
    private var pendingGoTo = false
    private var pendingFilters = CurationEngine.Filters("")
    private var serpStage = 0
    private var serpGeneration = 0
    private var serpConsentClicks = 0
    private var pendingType = ""
    private var lastSpokenUrl = ""
    private var lastClear = false
    private var scoutHits: List<ResearchSearch.Hit> = emptyList()
    private var scoutOffset = 0
    private var lastScoutQuery = ""
    private var lastScoutEngine = ""
    private var pendingScoutSerp = false
    private var scoutChain: List<String> = emptyList()
    private var scoutChainIndex = 0
    private var scoutSearchId = 0
    private var scoutPlainQuery = ""
    private var scoutWebQuery = ""
    private var scoutFilters = CurationEngine.Filters("")
    private var scoutCompare = false
    private var scoutAnnounced = false
    private val scoutFailures = mutableListOf<String>()
    private var armedEngine: String? = null
    private var heldInclude = listOf<String>()
    private var heldExclude = listOf<String>()
    private var heldDates = uk.pixelinteractor.app.scout.ScoutRouter.Dates()
    private var heldContext = ""
    private var heldContextKeywords = ""
    private var scoutDates = uk.pixelinteractor.app.scout.ScoutRouter.Dates()
    private var scoutExclude = listOf<String>()
    private var scoutSubject = ""
    private var scoutBaseQuery = ""
    private var scoutRunning = false
    private var ignoreSearchPages = false
    private var scoutSites: List<uk.pixelinteractor.app.scout.ScoutSites.Site> = emptyList()
    private var scoutSiteIndex = 0
    private var scoutSiteHits: MutableList<ResearchSearch.Hit> = mutableListOf()
    private var pendingSiteSerp = false
    private var pendingMainHits: List<ResearchSearch.Hit> = emptyList()
    private var pendingMainEngine = ""
    private var scoutSiteEngine = "Google"
    private var mediaPlaying = false
    private var lastYoutubeUrl = ""
    private var lastYoutubeTitle = ""
    private var lastYoutubeId = ""
    private var youtubeHits: List<uk.pixelinteractor.app.research.YoutubeSearch.Hit> = emptyList()
    private var loopItems: List<uk.pixelinteractor.app.scout.LoopGate.Item> = emptyList()
    private var loopIndex = 0
    private var loopGroups: MutableList<Pair<String, List<ResearchSearch.Hit>>> = mutableListOf()
    private var loopNews = false
    private var loopBatch = false
    private var lastPlainTopic = ""
    private var suppressScoutSpeak = false
    private val watsonLoop = WatsonLoop(context.filesDir)
    private val loop = watsonLoop.dictation
    private val extra = Watson094(context.filesDir)
    private var lastSerpShown = ""
    var keepListening = false
        private set
    var onKeepListening: ((Boolean) -> Unit)? = null
    var launchApp: ((String) -> Boolean)? = null
    var bringWatson: (() -> Boolean)? = null
    private var clipboardBefore = ""
    private var replyBaseline = ""
    private var lastPhonePackage = ""
    var clipboard: ((String) -> Unit)? = null
    var readClipboard: (() -> String)? = null
    var onHaptic: ((String) -> Unit)? = null
    var foregroundPackage: (() -> String)? = null
    private val dayResearch = watsonLoop.day
    private val playlists = watsonLoop.playlists
    private var playlistQueue: List<uk.pixelinteractor.app.research.PlaylistStore.Item> = emptyList()
    private var playlistAt = 0
    private var expectedUntil = 0L
    private var lastBuilt: uk.pixelinteractor.app.scout.SearchQuery.Built? = null
    private var lastRestrictive = false
    private var shortRetry = false
    private var lengthyOn = false
    private var lengthyTopic = ""
    private var lengthySeenSites = mutableListOf<String>()
    private var lengthyWords = mutableListOf<String>()
    private val portfolio = java.io.File(context.filesDir, "watson_portfolio.txt")
    private var readingPaused = false
    private var sectionIndex = 0
    private var keepReading = false
    private var joining = false
    private var joinBase = ""
    private val joinedUrls = mutableSetOf<String>()
    private var pageNextUrl = ""
    private var currentTopic = ""
    var readingDocument: Boolean = false
        private set
    var onDictating: ((Boolean) -> Unit)? = null
    var shareFile: ((java.io.File) -> Unit)? = null

    init {
        uk.pixelinteractor.app.scout.PortalGroups.attach(java.io.File(context.filesDir, "watson_trusted_sites.txt"))
    }
    var statusOnly: ((String) -> Unit)? = null

    fun onExternal(url: String) {
        speak("That link is not a web page. I did not open $url.")
    }

    fun onLoadError(message: String) {
        if (pendingSiteSerp) {
            logScoutFailure("site", "error")
            advanceSiteSearch()
            return
        }
        if (pendingSerpQuery.isNotBlank() || pendingScoutSerp) {
            logScoutFailure(scoutChain.getOrNull(scoutChainIndex) ?: "search", "error")
            advanceSerp("error")
            return
        }
        if (scoutRunning || ignoreSearchPages) return
        speak(message)
    }

    fun onPage(snapshot: PageDriver.Snapshot) {
        if (pendingSerpQuery.isNotBlank()) {
            val url = snapshot.url.lowercase()
            if (url.isBlank() || url == "about:blank") return
            pageTitle = snapshot.title
            pageUrl = snapshot.url
            pageText = snapshot.text
            headings = snapshot.headings
            links = snapshot.links
            if (serpHostMatches(snapshot.url)) handleSerpPage(serpGeneration)
            return
        }
        if ((scoutRunning || ignoreSearchPages) && isSearchEngineHost(snapshot.url)) return
        pageTitle = snapshot.title
        pageUrl = snapshot.url
        pageText = snapshot.text
        headings = snapshot.headings
        links = snapshot.links
        pageNextUrl = snapshot.nextUrl
        if (joining) {
            joining = false
            pageText = (joinBase + "\n\n" + snapshot.text).trim()
            joinBase = ""
            speak("Joined the next page. The document is ready to read.")
            return
        }
        maybeFetchGutenberg(snapshot.url)
        val host = hostOf(snapshot.url)
        driver.eval(WebBlockers.clearScript(extra.consentBySite[host] ?: extra.consentChoice)) { raw ->
            val clicked = raw.orEmpty().lowercase()
            val choice = when {
                clicked.contains("accept") -> "accept"
                clicked.contains("reject") || clicked.contains("deny") -> "reject"
                else -> ""
            }
            if (choice.isNotBlank()) extra.rememberConsent(host, choice)
        }
        extra.currentDocText = snapshot.text
        extra.currentDocTitle = snapshot.title
        extra.currentDocUrl = snapshot.url
        WebBlockers.inspect(snapshot.url, snapshot.title, snapshot.text)?.let { report ->
            val key = report.kind + snapshot.url
            if (key !in extra.announcedPaid) {
                extra.announcedPaid += key
                if (report.kind == "paid") {
                    extra.lastPaidTitle = snapshot.title.ifBlank { report.price }
                    extra.lastPurchaseUrl = snapshot.url
                }
                if (report.kind == "paywall") {
                    extra.pendingPaywallQuery = snapshot.title.ifBlank { currentTopic }
                    extra.blockedUrl = snapshot.url
                    speak(report.spoken + " Say yes please to look for an open copy, or no thanks to stay here.")
                } else {
                    extra.blockedUrl = snapshot.url
                    speak(report.spoken + if (report.kind == "robot") " I will wait while you complete it." else " Say use Mojeek or another source if this stays blocked.")
                }
            }
        }
        extra.resourceList = snapshot.links.map {
            uk.pixelinteractor.app.research.ResourcePick.Resource(
                it.title, it.url, uk.pixelinteractor.app.research.ResourcePick.kindOf(it.url, it.title)
            )
        }
        if (extra.blockedUrl.isNotBlank() && snapshot.url != extra.blockedUrl && snapshot.text.length > 40) {
            extra.blockedUrl = ""
            speak("The page changed. You are on ${snapshot.title.ifBlank { snapshot.url }}.")
        }
        if (extra.internetSession && snapshot.text.length > 80) {
            extra.folders.add(
                uk.pixelinteractor.app.research.FolderStore.Item(
                    snapshot.title.ifBlank { "Page" }, snapshot.url, snapshot.text, host, 
                    uk.pixelinteractor.app.research.FolderStore.stamp(), extra.folders.current,
                    AnswerCapture.subjectOf(snapshot.title, snapshot.text),
                    uk.pixelinteractor.app.research.FolderStore.typeOf(snapshot.url, snapshot.text),
                    uk.pixelinteractor.app.research.FolderStore.labelOf(snapshot.text)
                )
            )
            extra.trail += snapshot.url
            val onward = snapshot.links.filter { it.url.startsWith("http") && it.title.length >= 4 }.take(5)
            extra.onwardLinks = onward.map { it.title to it.url }
            if (onward.isNotEmpty()) {
                speak("Saved this page. Onward links: " + onward.mapIndexed { i, link -> "${i + 1}. ${link.title}" }.joinToString(". ") + " Say a number to follow one, or take this to Grok.")
            }
        }
        if (snapshot.url == lastSpokenUrl) return
        lastSpokenUrl = snapshot.url
        lastChunkStart = 0
        lastChunkEnd = 0
        listMode = ""
        speak(landedSpeech())
    }

    fun tickHaptics(now: Long) {
        val dictating = loop.dictating() || extra.askCollecting
        if (!dictating) return
        when (extra.haptic.tick(now, true)) {
            "pulse" -> onHaptic?.invoke("pulse")
            "send" -> {
                if (extra.askCollecting) hear("end all", spoken = false) else submitRequest()
            }
        }
    }

    private fun WatsonSessionReady(): Boolean = true

    fun noteSpeech(now: Long) {
        if (extra.haptic.speech(now)) onHaptic?.invoke("tick")
    }

    fun onShake() {
        if (!(loop.dictating() || extra.askCollecting)) return
        if (extra.haptic.shake(System.currentTimeMillis())) onHaptic?.invoke("tick")
    }

    fun clearBackgroundListen() {
        keepListening = false
        onKeepListening?.invoke(false)
    }

    fun hear(raw: String, spoken: Boolean = false) {
        noteSpeech(System.currentTimeMillis())
        val text = raw.trim()
        WatsonLog.heard(text)
        if (text.isBlank()) {
            if (!spoken) speak("I did not hear anything. Talk to Watson and try again.")
            return
        }
        try {
            hear10(text, spoken)
        } catch (error: Exception) {
            WatsonLog.block(text, error.message ?: "hear failed")
            speak("blocked")
        }
    }

    private var live = Watson10.State()
    private val visits = VisitBook(java.io.File(context.filesDir, "watson_visits.txt"))
    private val lastQuestionFile = java.io.File(context.filesDir, "watson_last_question.txt")
    private var lastQuestion = try { lastQuestionFile.takeIf { it.exists() }?.readText().orEmpty() } catch (_: Exception) { "" }
    private var lastAiName = "Grok"
    private var heldHandover = ""
    private var progressOn = false
    private var diagnoseView = ""
    private var navKind = "control"
    private var navCursor = -1
    private var linkItems: List<Pair<String, String>> = emptyList()
    private var categoryItems: List<String> = emptyList()

    private fun hear10(text: String, spoken: Boolean) {
        ensureVocab()
        val decision = Watson10.decide(text, live)
        live = Watson10.apply(live, decision)
        WatsonLog.step(text, "interpreted", decision.action, !decision.ignore)
        if (decision.ignore) {
            // v41: let Sage interpret loose phrasing; if Sage is unreachable, say so and use built-in parsing.
            if (live.session == Watson10.Session.NONE && text.split(" ").size >= 2) {
                askSage(text, allowWhenIgnored = true)
                return
            }
            WatsonLog.step(text, "passed", "ignored outside a session", true)
            return
        }
        when (decision.action) {
            "wake" -> speak("I'm awake.")
            "sleep" -> speak("Going to sleep. Say wake up Dr Watson when you want me.")
            "goodbye" -> speak("Au revoir.")
            "stop" -> {
                stopProgress()
                interruptReading()
            }
            "open-command", "open-dictation", "end-command", "end-dictation",
            "delete-dictation", "delete-commands", "delete-all", "parked", "old-mode" -> {
                if (decision.action == "open-dictation") onDictating?.invoke(true)
                if (decision.action == "end-dictation" || decision.action == "open-command") onDictating?.invoke(false)
                if (decision.action == "end-dictation" && decision.text.isNotBlank()) {
                    appendDictation(decision.text)
                }
                speak(decision.speak)
            }
            "dictate" -> appendDictation(text)
            "brief-add" -> speak(decision.speak.ifBlank { "Added to the brief." })
            "send" -> sendBrief()
            "send-again" -> {
                if (lastQuestion.isBlank()) speak("There is no last question.")
                else {
                    live = live.copy(brief = Watson10.Brief(intent = "research", dictation = lastQuestion, waiting = true))
                    sendBrief()
                }
            }
            "next-ai" -> {
                val next = uk.pixelinteractor.app.research.AiApps.nextAfter(lastAiName)
                if (next == null) speak("There is no next AI.")
                else if (lastQuestion.isBlank()) speak("There is no last question.")
                else relayAi10(next.name, lastQuestion)
            }
            "send-doc" -> sendDocument(text)
            "diagnostics" -> speak(diagnosticsText())
            "diagnose-start" -> speak(decision.speak)
            "diagnose-view" -> {
                diagnoseView = text
                speak(decision.speak)
                openAiOnly("Grok")
            }
            "diagnose-send" -> {
                val report = WatsonLog.readAll().ifBlank { WatsonLog.lastBlock.ifBlank { "No crash report yet." } }
                relayAi10("Grok", "$diagnoseView\n\n$text\n\nCrash report:\n$report")
            }
            "stuck-ready" -> {
                val prompt = heldHandover.ifBlank { live.brief.text() }
                if (prompt.isBlank()) speak("There is no brief to send.")
                else relayAi10(lastAiName.ifBlank { "Grok" }, prompt, relaunch = false)
            }
            "stuck-wait" -> speak(decision.speak)
            "choice" -> speak("Using ${decision.text}.")
            "command" -> runCommand10(text)
            else -> speak(decision.speak.ifBlank { "Added to the brief." })
        }
        WatsonLog.step(text, "displayed", decision.action, true)
    }

    private fun ensureVocab() {
        if (CommandVocab.ready()) return
        try {
            CommandVocab.load(context.assets.open("watson-1.0-thesaurus.txt").bufferedReader().readText())
        } catch (_: Exception) {
        }
    }

    private fun appendDictation(text: String) {
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
        val front = service?.foregroundPackage.orEmpty()
        val focused = service?.lastFocusedEditable
        val otherApp = front.isNotBlank() && front != context.packageName
        val stillFocused = focused != null && try {
            focused.refresh() && (focused.isFocused || focused.isAccessibilityFocused) &&
                (focused.packageName?.toString() == front)
        } catch (_: Exception) {
            false
        }
        if (otherApp && focused != null && !focused.isPassword && !stillFocused) {
            WatsonLog.step(text, "collected", "remembered text box is no longer focused; held in the brief buffer", true)
        }
        if (otherApp && focused != null && !focused.isPassword && stillFocused) {
            val typed = service?.typeIntoFocused(text) == true
            WatsonLog.step(text, "typed", if (typed) "typed into focused box in $front" else "type into box failed", typed)
            if (typed) {
                speak("Typed into the box.")
                return
            }
        }
        live = live.copy(brief = live.brief.copy(dictation = listOf(live.brief.dictation, text).filter { it.isNotBlank() }.joinToString(" ")))
        WatsonLog.step(text, "collected", "held in the brief buffer", true)
        speak("Held in the brief.")
    }

    private fun sendBrief() {
        val brief = live.brief
        if (brief.isEmpty()) {
            speak("There is no brief to send.")
            return
        }
        val aim = BriefAim.aim(brief, lastAiName)
        lastQuestion = aim.query.ifBlank { brief.text() }
        try { lastQuestionFile.writeText(lastQuestion) } catch (_: Exception) {}
        live = live.copy(brief = Watson10.Brief(), session = Watson10.Session.NONE)
        WatsonLog.step(lastQuestion, "passed", aim.dest.name, true)
        when (aim.dest) {
            BriefAim.Dest.WEB -> {
                speak("Searching for $lastQuestion.")
                scoutPlain(lastQuestion, googleOnly = false)
            }
            BriefAim.Dest.YOUTUBE -> {
                speak("Opening YouTube.")
                launchApp?.invoke("com.google.android.youtube")
                try {
                    val url = "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(lastQuestion, "UTF-8")
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                    WatsonLog.block(lastQuestion, "YouTube did not open")
                    speak("blocked")
                }
            }
            BriefAim.Dest.FREE_AI -> relayAi10(aim.ai.ifBlank { "Gemini" }, aim.prompt.ifBlank { lastQuestion })
            BriefAim.Dest.CURATE, BriefAim.Dest.GROK -> relayAi10(aim.ai.ifBlank { "Grok" }, aim.prompt.ifBlank { lastQuestion })
        }
    }

    private fun sendDocument(text: String) {
        val lower = Watson10.normal(text)
        val body = if (lower.contains("design")) {
            try { context.assets.open("watson-1.0-design.txt").bufferedReader().readText() } catch (_: Exception) { "" }
        } else WatsonLog.readAll()
        if (body.isBlank()) {
            WatsonLog.block(text, "document empty")
            speak("blocked")
            return
        }
        val ai = Watson10.namedAi(text).ifBlank { "Grok" }
        relayAi10(ai, body)
    }

    private fun diagnosticsText(): String {
        val block = WatsonLog.lastBlock.ifBlank { "Nothing is blocked." }
        val brief = live.brief.text().ifBlank { "empty" }
        val session = live.session.name.lowercase()
        return "Session $session. Brief $brief. Last block: $block"
    }

    // ---- Sage (PocketPal local server) and v41 handovers ----

    private var sageBusy = false
    private var sageDownAnnounced = false
    private var grokCollectPending = false
    private var lastHandoverApp = ""

    private fun installedApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        return try {
            pm.queryIntentActivities(intent, 0).map {
                pm.getApplicationLabel(it.activityInfo.applicationInfo).toString() to it.activityInfo.packageName
            }.distinctBy { it.second }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun launchPackage(pkg: String): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            lastHandoverApp = pkg
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Code launches the app. Returns a spoken result. */
    private fun launchSpokenApp(name: String): String {
        val hit = SagePlan.bestApp(name, installedApps()) ?: return "I cannot find an app called $name."
        WatsonLog.step(name, "passed", "launch " + hit.first, true)
        return if (launchPackage(hit.second)) "Opening " + hit.first + "." else blockedSpeak("could not open " + hit.first)
    }

    private fun googleSearch(query: String): String {
        if (query.isBlank()) return "What should I search for?"
        lastQuestion = query
        try { lastQuestionFile.writeText(query) } catch (_: Exception) {}
        return try {
            val url = "https://www.google.com/search?q=" + java.net.URLEncoder.encode(query, "UTF-8")
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            WatsonLog.step(query, "connected", "Google search opened", true)
            "Searching Google for $query."
        } catch (_: Exception) {
            blockedSpeak("Google search did not open")
        }
    }

    private fun askGrokWith(query: String) {
        grokCollectPending = true
        lastQuestion = query
        try { lastQuestionFile.writeText(query) } catch (_: Exception) {}
        relayAi10("Grok", query)
    }

    /** Share text into another app (handover). Falls back to launching the app. */
    private fun handoverTo(appName: String, text: String, transition: String) {
        val hit = SagePlan.bestApp(appName, installedApps())
        if (hit == null) {
            speak("I cannot find an app called $appName.")
            return
        }
        val payload = text.ifBlank { lastQuestion }
        var sent = false
        if (payload.isNotBlank()) {
            try {
                val share = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT, payload)
                    .setPackage(hit.second)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                if (share.resolveActivity(context.packageManager) != null) {
                    context.startActivity(share)
                    sent = true
                }
            } catch (_: Exception) {
            }
        }
        if (!sent) sent = launchPackage(hit.second)
        lastHandoverApp = hit.second
        WatsonLog.step(payload, "passed", "handover to " + hit.first + if (payload.isNotBlank()) " with text" else "", sent)
        if (!sent) {
            speak(blockedSpeak("handover to " + hit.first + " failed"))
            return
        }
        val words = transition.ifBlank { "Over to " + hit.first + "." }
        speak(words + " Say back to Watson to return.")
    }

    private fun workingBoxSpeech(): String {
        val items = extra.boxes.list("working")
        if (items.isEmpty()) return "The working box is empty."
        return "The working box has " + items.size + " items. " +
            items.takeLast(5).mapIndexed { i, item -> (i + 1).toString() + ". " + item.title }.joinToString(". ")
    }

    private fun sageStatus() {
        Thread {
            val result = SageClient.check(context)
            main.post {
                when (result) {
                    is SageClient.Result.Ok -> {
                        sageDownAnnounced = false
                        speak("Sage is ready" + if (result.content.isNotBlank()) ", serving " + result.content + "." else ".")
                    }
                    is SageClient.Result.Unreachable -> {
                        WatsonLog.block("sage", "unreachable: " + result.detail)
                        speak(SageClient.UNREACHABLE_SPEECH)
                    }
                    is SageClient.Result.Failed -> {
                        WatsonLog.block("sage", result.detail)
                        speak("Sage answered, but " + result.detail + ".")
                    }
                }
            }
        }.start()
    }

    /** Ask Sage to interpret a phrase the fixed commands did not handle. */
    private fun askSage(heard: String, allowWhenIgnored: Boolean) {
        if (sageBusy) {
            speak("Sage is still working on the last request.")
            return
        }
        sageBusy = true
        val apps = installedApps()
        Thread {
            val result = SageClient.chat(context, SagePlan.SYSTEM, SagePlan.userMessage(heard, apps.map { it.first }))
            main.post {
                sageBusy = false
                when (result) {
                    is SageClient.Result.Ok -> {
                        sageDownAnnounced = false
                        val plan = SagePlan.parse(result.content)
                        WatsonLog.step(heard, "interpreted", "Sage: " + plan.action.name.lowercase(), plan.action != SagePlan.Action.NONE)
                        runSagePlan(heard, plan, allowWhenIgnored)
                    }
                    is SageClient.Result.Unreachable -> {
                        WatsonLog.block(heard, "Sage unreachable: " + result.detail)
                        if (!sageDownAnnounced || !allowWhenIgnored) speak(SageClient.UNREACHABLE_SPEECH)
                        sageDownAnnounced = true
                        deterministicFallback(heard, allowWhenIgnored)
                    }
                    is SageClient.Result.Failed -> {
                        WatsonLog.block(heard, "Sage failed: " + result.detail)
                        speak("Sage could not help with that.")
                        deterministicFallback(heard, allowWhenIgnored)
                    }
                }
            }
        }.start()
    }

    private fun runSagePlan(heard: String, plan: SagePlan.Plan, allowWhenIgnored: Boolean) {
        when (plan.action) {
            SagePlan.Action.LAUNCH_APP -> speak(launchSpokenApp(plan.app.ifBlank { heard }))
            SagePlan.Action.GOOGLE_SEARCH -> speak(googleSearch(plan.query.ifBlank { Watson10.stripIntent(heard) }))
            SagePlan.Action.ASK_GROK -> askGrokWith(plan.query.ifBlank { heard })
            SagePlan.Action.HANDOVER -> handoverTo(plan.app, plan.query, plan.say)
            SagePlan.Action.NONE -> {
                if (!deterministicFallback(heard, allowWhenIgnored) && !allowWhenIgnored) speak("I'm not sure what to do with that.")
            }
        }
    }

    /** Built-in parsing used when Sage is unavailable or unsure. Returns true if it acted. */
    private fun deterministicFallback(heard: String, quiet: Boolean): Boolean {
        SagePlan.looseLaunchTarget(heard)?.let {
            speak(launchSpokenApp(it))
            return true
        }
        SagePlan.grokQuery(heard)?.let {
            askGrokWith(it)
            return true
        }
        SagePlan.looseSearchQuery(heard)?.let {
            speak(googleSearch(it))
            return true
        }
        val vocab = CommandVocab.match(heard) ?: CommandVocab.matchWithMoby(heard) { MobyLexicon.synonyms(context, it) }
        val canonical = vocab?.let { canonicalFor(it) }
        if (canonical != null) {
            WatsonLog.step(heard, "interpreted", "thesaurus: " + vocab + " -> " + canonical, true)
            speak(runPhone(canonical))
            return true
        }
        return false
    }

    /** Thesaurus intents that map to a phone command. */
    private fun canonicalFor(intent: String): String? = when (intent.uppercase()) {
        "WHERE AM I" -> "where am i"
        "HOME" -> "go home"
        "PAGE BACK" -> "go back"
        "SCROLL DOWN" -> "scroll down"
        "SCROLL UP" -> "scroll up"
        "TOP" -> "jump to top"
        "BOTTOM" -> "jump to bottom"
        "LIST CONTROLS" -> "list controls"
        "READ SCREEN" -> null
        else -> null
    }

    /** Handles v41 phrases. Returns true if handled. */
    private fun sageCommand(raw: String): Boolean {
        val text = Watson10.stripFiller(raw)
        if (text in setOf("sage", "is sage there", "is sage ready", "check sage", "sage status", "is sage working")) {
            sageStatus()
            return true
        }
        if (text in setOf("working box", "read the working box", "list the working box", "what's in the working box", "whats in the working box")) {
            speak(workingBoxSpeech())
            return true
        }
        if (text == "return to watson" || text == "watson come back" || text == "come back watson") {
            returnToWatson()
            speak("Back in Watson.")
            return true
        }
        if (text.startsWith("google ")) {
            speak(googleSearch(text.removePrefix("google ").trim()))
            return true
        }
        SagePlan.grokQuery(raw)?.let {
            askGrokWith(it)
            return true
        }
        val share = Regex("^(?:share|pass|hand over|handover|send) (?:this|that|it)?\\s*(?:to|with) (.+)$").find(text)
        if (share != null && (text.startsWith("share") || text.startsWith("pass") || text.startsWith("hand"))) {
            handoverTo(share.groupValues[1].removeSuffix(" app").trim(), lastQuestion.ifBlank { extra.lastReply }, "")
            return true
        }
        val loose = SagePlan.looseLaunchTarget(raw)
        if (loose != null) {
            // Code matches the name first; Sage only helps if no installed app matches well.
            val direct = SagePlan.bestApp(loose, installedApps())
            if (direct != null) speak(launchSpokenApp(loose)) else askSage(raw, false)
            return true
        }
        return false
    }

    private fun runCommand10(raw: String) {
        val text = Watson10.stripFiller(raw)
        if (Watson10.parkedPhrase(raw)) {
            speak("That is parked.")
            return
        }
        if (sageCommand(raw)) return
        // Outside a session, a research or search request runs straight away instead of being stored.
        // Collect stays a phone action so "collect links" is not turned into a web search.
        if (live.session == Watson10.Session.NONE) {
            val intent = Watson10.researchIntent(raw)
            if (intent != null && intent != "collect") {
                val query = Watson10.stripIntent(raw)
                if (query.isBlank()) {
                    speak("What should I search for?")
                } else if (intent == "research" || intent == "curate" || Watson10.namedAi(raw) == "Grok") {
                    askGrokWith(query)
                } else {
                    speak(googleSearch(query))
                }
                return
            }
        }
        if (text == "help" || text == "what can i say") {
            speak("Say command mode or dictation mode. In command mode, tap, go to, list controls, next heading. After end dictation or end command, say send.")
            return
        }
        if (text == "repeat what i said" || text == "what did you hear") {
            speak(extra.lastPrompt.ifBlank { "I have nothing to repeat." })
            return
        }
        extra.lastPrompt = raw
        if (text == "back to watson") {
            returnToWatson()
            speak("Back in Watson.")
            return
        }
        if (text == "close list") {
            uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.closeList()
            live = live.copy(listOpen = false)
            speak("List closed.")
            return
        }
        if (text.startsWith("synonym") || text.startsWith("suggest")) {
            val word = text.substringAfter(" ").trim()
            speak(MobyLexicon.suggest(context, word.ifBlank { live.brief.dictation.substringAfterLast(" ") }))
            return
        }
        val vocab = CommandVocab.match(raw) ?: CommandVocab.matchWithMoby(raw) { MobyLexicon.synonyms(context, it) }
        WatsonLog.step(raw, "interpreted", vocab ?: "command", true)
        if (text == "where am i" || text == "what app is this" || text == "what page is this") {
            speak(frontName())
            return
        }
        if (text in setOf("tap back", "click back", "press back", "previous", "go back", "back a page") ||
            text == "volver" || text == "retour" || text == "zuruck" || text == "zurück"
        ) {
            if (live.diagnostics && (text == "previous" || text.startsWith("go back"))) {
                moveNav(-1)
                return
            }
            uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.goBack()
            speak("Going back.")
            return
        }
        if (!live.diagnostics && (text == "previous control" || text == "back one")) {
            uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.goBack()
            speak("Going back.")
            return
        }
        if (live.diagnostics && (text == "previous control" || text == "back one" || text.startsWith("go back "))) {
            val n = uk.pixelinteractor.app.scout.PlaylistName.number(text.substringAfterLast(" ")) ?: 1
            moveNav(-n)
            return
        }
        if (text == "go home" || text == "home screen" || text == "back to the home screen" || text == "home") {
            uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.goHome()
            speak("Going home.")
            return
        }
        if (text.startsWith("go to ") || text.startsWith("open ") || text.startsWith("launch ") || text.startsWith("take me to ")) {
            speak(goTo10(raw))
            return
        }
        if (text.startsWith("list") || text in setOf("controls", "links", "headings", "buttons", "text fields", "images", "paragraphs", "grid", "go to grid", "show numbers")) {
            speak(list10(text))
            return
        }
        if (text.startsWith("collect")) {
            speak(collect10(text))
            return
        }
        if (text == "more") {
            if (live.lastList == "results" || listMode == "results") {
                hearLegacyMore()
            } else {
                uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.swipeDir("down")
                speak("Moved down.")
            }
            return
        }
        if (text == "next" || text.startsWith("next ") || text == "skip" || text.startsWith("skip ") ||
            uk.pixelinteractor.app.scout.PlaylistName.number(text) != null
        ) {
            speak(jump10(text))
            return
        }
        if (text == "read the screen" || text == "read what's on screen" || text == "whats here" || text == "what's here") {
            val focused = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.nodes()
                ?.firstOrNull { it.node.isAccessibilityFocused }?.label
            speak(focused?.ifBlank { null } ?: uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.visibleText()?.take(400) ?: "I cannot read the screen.")
            return
        }
        if (text == "find" || text.startsWith("find on this")) {
            speak("What should I find on this page?")
            return
        }
        if (text.startsWith("find ") && !text.startsWith("find me") && !text.startsWith("find out") && !text.startsWith("find information")) {
            speak(runPhone("find ${text.removePrefix("find ").trim()}"))
            return
        }
        if (text == "play" || text.startsWith("play ")) {
            speak(runPhone("play"))
            return
        }
        if (text.startsWith("download")) {
            if (text.contains("youtube")) speak("YouTube downloading is left to you.")
            else speak(runDownload(raw))
            return
        }
        if (text == "skip to main article" || text == "skip to content" || text == "main content") {
            speak(runPhone("main content"))
            return
        }
        // Thesaurus: a variation that matches the vocabulary (directly or through Moby) runs that command.
        val variation = vocab?.let { canonicalFor(it) }
        if (variation != null && !text.startsWith(variation)) {
            WatsonLog.step(raw, "interpreted", "thesaurus: " + vocab + " -> " + variation, true)
            speak(runPhone(variation))
            return
        }
        if (vocab == null && text.split(" ").size >= 2) {
            askSage(raw, allowWhenIgnored = false)
            return
        }
        speak(runPhone(commandForPhone(raw)))
    }

    private fun hearLegacyMore() {
        scoutOffset += 5
        val slice = scoutHits.drop(scoutOffset).take(5)
        speak(if (slice.isEmpty()) "There are no more results." else slice.mapIndexed { i, hit -> "${scoutOffset + i + 1}. ${hit.title}" }.joinToString(". "))
    }

    private fun commandForPhone(raw: String): String {
        val text = Watson10.stripFiller(raw)
        return when {
            text.startsWith("click ") -> "tap " + text.removePrefix("click ").trim()
            text == "click" -> "tap"
            text.startsWith("press ") && text != "press back" -> "tap " + text.removePrefix("press ").trim()
            else -> raw
        }
    }

    private fun goTo10(raw: String): String {
        var name = Watson10.stripFiller(raw)
            .removePrefix("go to ").removePrefix("open ").removePrefix("launch ")
            .removePrefix("take me to ").removePrefix("link ").trim()
        if (name.endsWith(" up")) name = name.removeSuffix(" up").trim() + " app"
        if (name.endsWith(" app") || name.endsWith(" application")) {
            val app = name.removeSuffix(" application").removeSuffix(" app").trim()
            return openNamedApp(app)
        }
        val number = uk.pixelinteractor.app.scout.PlaylistName.number(name)
        if (number != null) {
            if (!live.listOpen && extra.controlBook.entries.isEmpty() && linkItems.isEmpty()) {
                return "There are no numbers yet."
            }
            return jump10(number.toString())
        }
        if (name == "grid") return list10("go to grid")
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            ?: return blockedSpeak("accessibility off")
        val hit = service.nodes().firstOrNull { it.label.contains(name, true) }
        if (hit != null) {
            hit.node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
            val confident = hit.label.isNotBlank() && (hit.clickable || hit.heading || hit.editable)
            onHaptic?.invoke(if (confident) "control:${kindOf(hit)}" else "unsure")
            navCursor = service.nodes().indexOf(hit)
            return hit.label.ifBlank { "Arrived." }
        }
        list10("list links")
        return "I could not find $name. Here is the list."
    }

    private fun openNamedApp(name: String): String {
        val apps = context.packageManager.getInstalledApplications(0)
        val match = apps.firstOrNull {
            context.packageManager.getApplicationLabel(it).toString().equals(name, true) ||
                context.packageManager.getApplicationLabel(it).toString().contains(name, true)
        }
        val launch = match?.let { context.packageManager.getLaunchIntentForPackage(it.packageName) }
        if (launch != null) {
            context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Opening $name."
        }
        return "I cannot find the $name app."
    }

    private fun list10(text: String): String {
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            ?: return blockedSpeak("accessibility off")
        val count = uk.pixelinteractor.app.scout.PlaylistName.number(text.filter { it.isDigit() || it == ' ' }.trim()) ?: 8
        val kind = when {
            text.contains("link") -> "link"
            text.contains("heading") -> "heading"
            text.contains("button") -> "button"
            text.contains("field") || text.contains("text") -> "text field"
            text.contains("image") -> "image"
            text.contains("paragraph") -> "paragraph"
            else -> "control"
        }
        navKind = kind
        if (kind == "control" || text.contains("grid") || text.contains("control")) {
            extra.listingControls = true
            extra.lastList = "controls"
            extra.controlBook = extra.controlBook.copy(
                entries = snapshotEntries(service),
                offset = 0,
                showAll = true,
                verbose = false,
                screenWidth = service.resources.displayMetrics.widthPixels,
                screenHeight = service.resources.displayMetrics.heightPixels
            )
            live = live.copy(lastList = "controls", listOpen = true)
            val spoken = extra.controlBook.entries.take(count).let { slice ->
                if (slice.isEmpty()) "I cannot see controls."
                else {
                    val extraCount = extra.controlBook.entries.size
                    uk.pixelinteractor.app.research.ControlBook.speakBatch(extra.controlBook.copy(entries = slice, showAll = true), slice.size) +
                        if (extraCount < count && text.any { it.isDigit() }) " There are $extraCount." else ""
                }
            }
            service.showList(extra.controlBook.entries.take(count).map { "${it.number}. ${it.name}, ${it.kind}" })
            return spoken
        }
        val items = categoryNodes(service, kind)
        categoryItems = items.map { it.label }
        if (kind == "link") {
            linkItems = items.map { it.label to uk.pixelinteractor.app.a11y.NodeWalker.destinationOf(it.node) }
            live = live.copy(lastList = "links", listOpen = true)
        } else {
            live = live.copy(lastList = kind, listOpen = true)
        }
        val slice = items.take(count)
        service.showList(slice.mapIndexed { i, node -> "${i + 1}. ${node.label.ifBlank { kind }}" })
        if (slice.isEmpty()) return "I cannot see ${kind}s."
        val more = if (items.size < count && text.any { it.isDigit() }) " There are ${items.size}." else ""
        return slice.mapIndexed { i, node -> "${i + 1}. ${node.label.ifBlank { kind }}" }.joinToString(". ") + more
    }

    private fun categoryNodes(service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService, kind: String): List<uk.pixelinteractor.app.a11y.ScreenNode> {
        val nodes = service.nodes().filter { it.visible && !it.password }
        return when (kind) {
            "link" -> nodes.filter { it.clickable && (it.className.contains("Link", true) || uk.pixelinteractor.app.a11y.NodeWalker.destinationOf(it.node).isNotBlank() || it.label.contains("http")) }
                .ifEmpty { nodes.filter { it.clickable } }
            "heading" -> nodes.filter { it.heading }
            "button" -> nodes.filter { it.className.contains("Button", true) || (it.clickable && !it.editable) }
            "text field" -> nodes.filter { it.editable }
            "image" -> nodes.filter { it.className.contains("Image", true) }
            "paragraph" -> nodes.filter { !it.clickable && it.label.length > 40 }
            else -> nodes.filter { it.clickable || it.editable || it.checkable }
        }
    }

    private fun jump10(text: String): String {
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            ?: return blockedSpeak("accessibility off")
        val number = uk.pixelinteractor.app.scout.PlaylistName.number(text)
        if (number != null) {
            when (live.lastList) {
                "controls" -> return runPhone("tap $number")
                "links" -> {
                    val link = linkItems.getOrNull(number - 1) ?: return "There is no link $number."
                    val earlier = visits.mention(link.second)
                    visits.remember(currentTopic.ifBlank { "link" }, link.second, link.first)
                    if (link.second.startsWith("http")) {
                        driver.open(link.second)
                        return "Opening ${link.first}. $earlier".trim()
                    }
                    return runPhone("tap ${link.first}")
                }
                else -> {
                    val item = categoryItems.getOrNull(number - 1) ?: return "There is no item $number."
                    return item
                }
            }
        }
        val step = uk.pixelinteractor.app.scout.PlaylistName.number(text.filter { it.isDigit() || it == ' ' }.trim()) ?: 1
        val kind = when {
            text.contains("heading") -> "heading"
            text.contains("link") -> "link"
            text.contains("paragraph") -> "paragraph"
            text.contains("image") -> "image"
            text.contains("field") || text.contains("text") -> "text field"
            text.contains("control") -> "control"
            else -> navKind
        }
        navKind = kind
        val nodes = if (kind == "control") service.nodes().filter { it.visible && (it.clickable || it.editable) }
        else categoryNodes(service, kind)
        if (nodes.isEmpty()) return "I cannot see a $kind."
        navCursor = (navCursor + step).coerceIn(0, nodes.lastIndex)
        val hit = nodes[navCursor]
        hit.node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        val confident = hit.label.isNotBlank() && kind != "paragraph"
        onHaptic?.invoke(if (confident) "control:${kindOf(hit)}" else "unsure")
        return hit.label.ifBlank { "Unlabelled $kind." }
    }

    private fun moveNav(delta: Int) {
        navCursor = (navCursor + delta).coerceAtLeast(0)
        speak(jump10("next"))
    }

    private fun collect10(text: String): String {
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
        if (text.contains("reference")) {
            val reply = extra.lastReply
            val links = Regex("""https?://\S+""").findAll(reply).map { it.value.trimEnd('.', ',', ')') }.toList()
            linkItems = links.map { it to it }
            live = live.copy(lastList = "links", listOpen = true)
            if (links.isEmpty()) return "I have no references yet."
            val first = links.take(5).mapIndexed { i, url -> "${i + 1}. $url" }.joinToString(". ")
            val rest = if (links.size > 5) " And ${links.size - 5} more." else ""
            service?.showList(links.take(5).mapIndexed { i, url -> "${i + 1}. $url" })
            return first + rest
        }
        if (text.contains("this page") || text.contains("this information")) {
            val body = pageText.ifBlank { service?.articleTextFromScreen().orEmpty() }
            val cleaned = body.lineSequence().filterNot { it.contains("advert", true) || it.contains("sponsored", true) }.joinToString("\n")
            try {
                java.io.File(context.filesDir, "watson_collected.txt").writeText(cleaned)
            } catch (_: Exception) {
            }
            return if (cleaned.isBlank()) blockedSpeak("nothing to collect") else "Saved this page."
        }
        if (service == null) return blockedSpeak("accessibility off")
        val links = categoryNodes(service, "link")
        linkItems = links.map { node ->
            val url = uk.pixelinteractor.app.a11y.NodeWalker.destinationOf(node.node)
            node.label to url
        }
        live = live.copy(lastList = "links", listOpen = true)
        extra.lastList = "links"
        service.showList(linkItems.mapIndexed { i, pair -> "${i + 1}. ${pair.first}" })
        if (linkItems.isEmpty()) return "I cannot see links."
        return linkItems.mapIndexed { i, pair ->
            val earlier = visits.mention(pair.second)
            visits.remember("collect", pair.second, pair.first)
            "${i + 1}. ${pair.first}${if (earlier.isBlank()) "" else " $earlier"}"
        }.joinToString(". ")
    }

    private fun kindOf(node: uk.pixelinteractor.app.a11y.ScreenNode): String = when {
        node.editable -> "text box"
        node.heading -> "heading"
        node.className.contains("Button", true) -> "button"
        node.clickable -> "link"
        else -> "control"
    }

    private fun blockedSpeak(detail: String): String {
        WatsonLog.block("", detail)
        return "blocked"
    }

    private fun hearLegacy(raw: String, spoken: Boolean = false) {
        val text = raw.trim()
        val prepared = TalkEntry.prepare(text)
        val rewritten = prepared.rewritten
        val cleaned = uk.pixelinteractor.app.scout.LoopPunct.commandForm(prepared.cleaned)
        syncLoop()
        val routed = ModeRouter.route(text, extra.routerState())
        SpokenRoute.decide(prepared.cleaned, TalkEntry.stateOf(extra))
        if (extra.talkBackLearning && routed.action != "phone" && uk.pixelinteractor.app.scout.LoopPunct.normal(cleaned) != "done exploring") {
            return
        }
        if (executeRoute(routed, text, prepared.cleaned, spoken)) return
        if (AskRoute.isAsk(text) || AskRoute.isAsk(prepared.cleaned) || extra.askCollecting) {
            if (handle094(prepared.cleaned.ifBlank { rewritten })) {
                onDictating?.invoke(extra.askCollecting || loop.dictating())
                return
            }
            speak(AskRoute.heardBack(text))
            return
        }
        if (handle094(prepared.cleaned)) {
            onDictating?.invoke(extra.askCollecting || loop.dictating())
            return
        }
        if (handleDragon(rewritten, spoken)) return
        if (listMode == "results" && scoutHits.isNotEmpty() && cleaned.split(" ").size <= 4 &&
            !uk.pixelinteractor.app.scout.LoopGate.isShortCommand(cleaned) &&
            !uk.pixelinteractor.app.scout.LoopGate.isCommandPhrase(cleaned) &&
            uk.pixelinteractor.app.scout.LoopGate.opener(cleaned) == null
        ) {
            val hit = scoutHits.firstOrNull { it.title.contains(cleaned, true) }
            if (hit != null) {
                ignoreSearchPages = false
                driver.holdSearchPages(false)
                speak("Opening ${hit.title}.")
                driver.open(hit.url)
                return
            }
        }
        handleLoop(cleaned, spoken)?.let { return }
        val command = TalkCommands.parse(cleaned)
        if (uk.pixelinteractor.app.scout.ScoutRouter.isNavigationUtterance(cleaned) || isAppCommand(command.kind)) {
            if (command.kind != TalkCommands.Kind.PICK) lastClear = false
            dispatchCommand(command, text)
            return
        }
        val route = uk.pixelinteractor.app.scout.ScoutRouter.parse(text)
        if (route.engine != null) {
            val expected = consumeExpected()
            if (spoken && !uk.pixelinteractor.app.scout.ScoutGate.acceptsSpoken(text, expected)) {
                statusOnly?.invoke("Ignored")
                return
            }
            if (route.holdOnly()) holdRoute(route) else scout(text)
            return
        }
        if (route.holdOnly()) {
            val expected = consumeExpected()
            if (spoken && !uk.pixelinteractor.app.scout.ScoutGate.acceptsSpoken(text, expected)) {
                statusOnly?.invoke("Ignored")
                return
            }
            holdRoute(route)
            return
        }
        val fallback = TalkCommands.scoutFallback(text, driver.pageOpen, listMode.isNotBlank())
        if (fallback != null) {
            dispatchCommand(TalkCommands.parse(cleaned), text)
            return
        }
        if (command.kind != TalkCommands.Kind.PICK) lastClear = false
        if (command.kind == TalkCommands.Kind.RESEARCH) {
            speak(AskRoute.heardBack(text))
            return
        }
        dispatchCommand(command, cleaned)
    }

    private fun executeRoute(route: ModeRouter.Route, raw: String, cleaned: String, spoken: Boolean): Boolean {
        if (route.fallthrough || route.step == "free") return false
        when (route.action) {
            "stop" -> {
                interruptReading()
                speak("Stopped.")
            }
            "help" -> speak(route.speak)
            "sleep", "wake" -> return false
            "exit" -> {
                if (extra.activeMode == ModeRouter.Mode.FREE) speak("You are not in a mode.")
                else {
                    val wanted = ModeRouter.parseMode(route.target)
                    if (wanted != null && wanted != extra.activeMode) speak("You are in ${ModeRouter.modeName(extra.activeMode)}.")
                    else {
                        extra.leaveMode()
                        speak("Free browsing.")
                    }
                }
            }
            "enter", "research curation", "research internet" -> {
                val mode = when (route.action) {
                    "research curation", "research internet" -> ModeRouter.Mode.RESEARCH
                    else -> ModeRouter.parseMode(route.target.ifBlank { cleaned }) ?: ModeRouter.Mode.FREE
                }
                if (mode == ModeRouter.Mode.FREE) speak("I heard $raw.")
                else {
                    extra.enterMode(mode, curationOn = route.action == "research curation", internet = route.action == "research internet")
                    speak(ModeRouter.modeName(mode).replaceFirstChar { it.uppercase() } + ".")
                    if (route.action == "research internet") {
                        val topic = cleaned.substringAfter("internet", "").trim().ifBlank { extra.folders.currentFolder()?.question.orEmpty() }
                        if (topic.isNotBlank()) scoutPlain(topic, googleOnly = true)
                    }
                    if (route.action == "research curation") handle094("curation mode")
                }
            }
            "back to watson" -> {
                extra.leaveMode()
                returnToWatson()
                speak("Back in Watson.")
            }
            "back to research" -> {
                extra.leaveMode()
                return false
            }
            "scratch" -> return false
            "repeat" -> speak(extra.lastPrompt.ifBlank { "I have nothing to repeat." })
            "answer" -> {
                if (extra.pendingSave.isNotBlank() && (cleaned.contains("yes") || cleaned.contains("download"))) {
                    val url = extra.pendingSave
                    extra.pendingSave = ""
                    speak(FileDownload.save(context, url, "media"))
                    return true
                }
                return false
            }
            "ignore number" -> speak("Please answer yes or no.")
            "ask go to" -> speak(route.speak)
            "refuse app" -> speak(route.speak)
            "heard" -> speak(route.speak.ifBlank { AskRoute.heardBack(raw) })
            "ask" -> {
                if (!handle094(cleaned.ifBlank { raw })) speak(AskRoute.heardBack(raw))
                else onDictating?.invoke(extra.askCollecting || loop.dictating())
            }
            "bullet" -> {
                val numbered = BulletSplit.numbered(raw)
                speak(numbered)
                if (AskRoute.isAsk(raw) || extra.askCollecting) handle094(numbered.replace("\n", ". "))
            }
            "go to" -> speak(runGoTo(cleaned))
            "where" -> speak(frontName())
            "phone" -> speak(runPhone(cleaned))
            "browse" -> speak(runBrowse(cleaned))
            "entertain" -> speak(runEntertain(cleaned))
            "download" -> speak(runDownload(cleaned))
            "research", "research number", "search" -> {
                if (route.action == "research number") {
                    val n = uk.pixelinteractor.app.scout.PlaylistName.number(cleaned)
                    if (n != null && extra.lastList == "onward") {
                        val link = extra.onwardLinks.getOrNull(n - 1)
                        if (link != null) {
                            speak("Opening ${link.first}.")
                            driver.open(link.second)
                            return true
                        }
                    }
                }
                if (!handle094(cleaned)) {
                    if (route.action == "search" || ModeRouter.route(cleaned, extra.routerState()).action == "search") {
                        scoutPlain(cleaned, googleOnly = true)
                    } else speak(AskRoute.heardBack(raw))
                }
            }
            else -> speak(AskRoute.heardBack(raw))
        }
        return true
    }

    private fun frontName(): String {
        val pkg = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.foregroundPackage.orEmpty()
        if (pkg.isBlank()) return pageTitle.ifBlank { "I cannot tell where you are." }
        return try {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg
        }
    }

    private fun runGoTo(cleaned: String): String {
        val lower = cleaned.lowercase()
        if (lower.startsWith("go to heading")) return "Say that while reading."
        val target = cleaned.substringAfter(" ").substringAfter(" ").ifBlank { cleaned.substringAfter(" ") }.trim()
            .removePrefix("the ").removeSuffix(" app").trim()
        if (extra.activeMode == ModeRouter.Mode.APPLICATION && (lower.contains(" page") || lower.startsWith("go to page"))) {
            val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance ?: return "Watson accessibility is off."
            service.goHome()
            service.swipeHome(!lower.contains("previous"))
            return "Moved toward that home screen page."
        }
        if (extra.activeMode == ModeRouter.Mode.APPLICATION && lower.endsWith(" tab")) {
            val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance ?: return "Watson accessibility is off."
            val name = target.removeSuffix(" tab").removeSuffix(" Tab")
            val tab = service.nodes().firstOrNull { it.label.contains(name, true) } ?: return "I cannot find the $name tab."
            val before = tab.label
            service.tapNode(tab)
            return "Pressed the $name tab. I will check it changed."
        }
        val apps = context.packageManager.getInstalledApplications(0)
        val app = apps.firstOrNull {
            MoveTo.cleanAppName(context.packageManager.getApplicationLabel(it).toString()) == MoveTo.cleanAppName(target)
        }
        val preferApp = extra.activeMode == ModeRouter.Mode.APPLICATION || lower.startsWith("launch ")
        if (preferApp && app != null) {
            val launch = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return "I could not open $target."
            context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            main.postDelayed({
                val front = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.activeWindowPackage().orEmpty()
                if (front != app.packageName) speak("I opened $target, but it is not in front yet.")
            }, 900)
            return "Opening $target."
        }
        val site = uk.pixelinteractor.app.scout.ScoutSites.find(target).firstOrNull()
        if (site != null || target.startsWith("http")) {
            val url = if (target.startsWith("http")) target else "https://${site!!.domain}"
            driver.open(url)
            return "Opening $target."
        }
        if (app != null) {
            val launch = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return "I could not open $target."
            context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Opening $target."
        }
        return "I could not find $target."
    }

    private fun runBrowse(cleaned: String): String {
        val lower = cleaned.lowercase()
        if (lower == "links" || lower.contains("collect all the links")) {
            extra.browseKind = "links"
            extra.browseItems = links.map { "${it.title} ${it.url}" }
            extra.browseIndex = 0
            extra.lastList = "links"
            return if (extra.browseItems.isEmpty()) "I found no links." else extra.browseItems.mapIndexed { i, item -> "${i + 1}. ${item.substringBefore(" http")}" }.joinToString(". ")
        }
        if (lower.contains("heading")) {
            extra.browseKind = "headings"
            extra.browseItems = headings
            extra.browseIndex = 0
            extra.lastList = "headings"
            if (headings.isEmpty()) return "There is no heading structure on this page."
            val level = Regex("""level (\w+)""").find(lower)?.groupValues?.get(1)
            if (level != null) extra.headingLevelFilter = uk.pixelinteractor.app.scout.PlaylistName.number(level) ?: 0
            return headings.mapIndexed { i, item -> "${i + 1}. $item" }.joinToString(". ")
        }
        if (lower == "brief summary" || lower == "main body" || lower == "skip to content" || lower == "skip to main body") {
            return pageText.split(Regex("(?<=[.!?])\\s+")).take(3).joinToString(" ").ifBlank { "I cannot read this page yet." }
        }
        if (lower.startsWith("find ")) {
            val words = lower.removePrefix("can you find ").removePrefix("find ").removePrefix("on this page").trim()
            val hit = pageText.split(Regex("(?<=[.!?])\\s+")).firstOrNull { it.contains(words, true) }
            return hit ?: "I cannot find $words on this page."
        }
        val step = when {
            lower == "next" || lower == "skip" -> 1
            lower.startsWith("skip ") -> uk.pixelinteractor.app.scout.PlaylistName.number(lower.removePrefix("skip ").trim()) ?: 1
            lower == "previous" || lower == "go back" -> -1
            lower.startsWith("go back ") -> -(uk.pixelinteractor.app.scout.PlaylistName.number(lower.removePrefix("go back ").trim()) ?: 1)
            else -> 0
        }
        val number = uk.pixelinteractor.app.scout.PlaylistName.number(lower)
        if (number != null && extra.browseItems.isNotEmpty()) {
            extra.browseIndex = (number - 1).coerceIn(0, extra.browseItems.lastIndex)
            return extra.browseItems[extra.browseIndex]
        }
        if (step != 0 && extra.browseItems.isNotEmpty()) {
            extra.browseIndex = (extra.browseIndex + step).coerceIn(0, extra.browseItems.lastIndex)
            return extra.browseItems[extra.browseIndex]
        }
        if (lower == "open this link" || lower == "follow this link") {
            val item = extra.browseItems.getOrNull(extra.browseIndex) ?: return "No link is chosen."
            val url = item.substringAfterLast(" ")
            if (url.startsWith("http")) driver.open(url)
            return "Opening ${item.substringBefore(" http")}."
        }
        if (lower.startsWith("skip to next page") || lower == "page down") {
            if (pageNextUrl.isNotBlank()) driver.open(pageNextUrl) else return "There is no next page link."
            return "Opening the next page."
        }
        return pageText.take(240).ifBlank { "I cannot read this page yet." }
    }

    private fun runEntertain(cleaned: String): String {
        val lower = cleaned.lowercase()
        if (lower == "play it" || lower == "play this playlist") {
            return "Playing the playlist just curated."
        }
        if (lower.startsWith("play ") || lower.startsWith("download ")) {
            val title = cleaned.substringAfter(" ").replace("from the media box", "").trim()
            if (lower.startsWith("download ")) return runDownload(cleaned)
            val item = MediaPlay.match(extra.boxes.list("media"), title, extra.folders.current)
                ?: return "I cannot find $title in the media box."
            val online = try {
                val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                cm.activeNetwork != null
            } catch (_: Exception) { true }
            val plan = MediaPlay.plan(item, online)
            if (plan.kind == "file" && plan.file.isNotBlank()) {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.fromFile(java.io.File(plan.file))).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } else if (plan.url.isNotBlank() && plan.kind == "youtube") {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(plan.url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } else if (plan.kind == "youtube-downloads") {
                launchApp?.invoke("com.google.android.youtube")
                val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
                service?.tapNamed("Downloads", false)
                val hit = service?.tapNamed(plan.title, false).orEmpty()
                if (!hit.startsWith("Tapped") && !hit.startsWith("Opening")) return "${plan.title} is not in YouTube Downloads."
            } else if (item.link.isBlank()) {
                return "I cannot play ${item.title}. The saved link is missing."
            }
            return plan.spoken
        }
        if (!handle094(cleaned)) {
            val command = TalkCommands.parse(cleaned)
            dispatchCommand(command, cleaned)
        }
        return ""
    }

    private fun runDownload(cleaned: String): String {
        val title = cleaned.substringAfter(" ").trim()
        val media = Regex("""https?://\S+\.(?:mp3|mp4|m4a|pdf|apk|zip)""", RegexOption.IGNORE_CASE).find(pageText + " " + pageUrl)?.value
        if (media.isNullOrBlank()) return "I cannot find a downloadable file. I will not save the web page as a download."
        if (media.contains("youtube.com") || media.contains("youtu.be")) return "I will not download YouTube media."
        extra.pendingSave = media
        return "Where do you want to save it to?"
    }

    private fun headingLevelOf(node: uk.pixelinteractor.app.a11y.ScreenNode): Int {
        val extras = node.node.extras
        val raw = extras?.get("headingLevel")?.toString()
            ?: extras?.getCharSequence("chromeRole")?.toString().orEmpty()
        Regex("""(\d)""").find(raw)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
        return 0
    }

    private fun bindLearning(service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService) {
        service.onLearnedControl = { label, viewId ->
            if (extra.talkBackLearning && label.isNotBlank()) {
                extra.learnedControls += "$label|$viewId"
            }
        }
        service.onAppChanged = { pkg ->
            if (pkg.isNotBlank() && extra.recentApps.lastOrNull() != pkg) extra.recentApps += pkg
        }
    }

    private fun saveMap(service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService) {
        val pkg = service.foregroundPackage.ifBlank { "unknown" }
        java.io.File(context.filesDir, "watson_map_$pkg.txt").writeText(extra.learnedControls.joinToString("\n"))
    }

    private fun handle094(cleaned: String): Boolean {
        val reply = TalkEntry.hear094(extra, cleaned)
        if (!reply.handled) return false
        if (reply.keepListening) {
            keepListening = true
            onKeepListening?.invoke(true)
        }
        if (reply.stopListening) {
            keepListening = false
            onKeepListening?.invoke(false)
        }
        if (reply.haptic.isNotBlank()) onHaptic?.invoke(reply.haptic)
        if (reply.speak.startsWith("PHONE:")) {
            speak(runPhone(reply.speak.removePrefix("PHONE:")))
            return true
        }
        if (reply.speak.isNotBlank()) speak(reply.speak)
        if (reply.askApp.isNotBlank()) relayAi(reply.askApp, reply.prompt)
        if (reply.bringWatson) returnToWatson()
        if (reply.bringBack) bringBackReply()
        if (reply.openUrl.isNotBlank()) {
            ignoreSearchPages = false
            driver.holdSearchPages(false)
            driver.open(if (reply.openUrl.startsWith("http")) reply.openUrl else "https://www.google.com/search?q=${java.net.URLEncoder.encode(reply.openUrl, "UTF-8")}")
        }
        if (reply.openApp.isNotBlank()) {
            if (launchApp?.invoke(reply.openApp) != true) speak("I could not open that app.")
        }
        if (reply.search.isNotBlank()) {
            pendingLeadQuery = reply.search
            val built = uk.pixelinteractor.app.scout.SearchQuery.build(reply.search)
            lastBuilt = built
            scoutPlain(built.query, googleOnly = true)
        }
        if (reply.playlistVideos.isNotEmpty()) {
            reply.playlistVideos.forEach { packed ->
                val title = packed.substringBefore("\t").ifBlank { packed }
                val url = packed.substringAfter("\t", packed)
                playlists.add("Videos", uk.pixelinteractor.app.research.PlaylistStore.Item(title, url, url))
            }
        }
        return true
    }

    private var pendingLeadQuery = ""
    private var serpRetried = false

    fun rankLeadHits(hits: List<ResearchSearch.Hit>): List<ResearchSearch.Hit> {
        if (pendingLeadQuery.isBlank()) return hits
        val held = extra.folders.currentFolder()?.let { folder ->
            (folder.seen + folder.items.map { it.link } + folder.items.map { it.title }).map { it.lowercase() }.toSet()
        }.orEmpty()
        val ranked = uk.pixelinteractor.app.research.LeadChase.rank(
            extra.lastLeadQuery.ifBlank { pendingLeadQuery },
            hits.map { it.title to it.url },
            held
        )
        pendingLeadQuery = ""
        return ranked.mapNotNull { pair -> hits.firstOrNull { it.url == pair.second } }
    }

    private fun relayAi(appName: String, prompt: String) = relayAi10(appName, prompt)

    private fun online(): Boolean {
        return try {
            val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            cm.activeNetwork != null
        } catch (_: Exception) {
            true
        }
    }

    private fun openAiOnly(appName: String) {
        val app = uk.pixelinteractor.app.research.AiApps.order.firstOrNull { it.name == appName } ?: return
        val pkg = findAiPackage(app) ?: return
        launchApp?.invoke(pkg)
    }

    private fun relayAi10(appName: String, prompt: String, relaunch: Boolean = true) {
        lastAiName = appName
        heldHandover = prompt
        extra.lastPrompt = prompt
        val app = uk.pixelinteractor.app.research.AiApps.order.firstOrNull { it.name.equals(appName, true) }
            ?: uk.pixelinteractor.app.research.AiApps.order.first()
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
        if (service == null) {
            WatsonLog.block(prompt, "accessibility off")
            speak("blocked")
            return
        }
        if (!online()) {
            WatsonLog.block(prompt, "no internet")
            speak("blocked")
            return
        }
        val pkg = findAiPackage(app)
        if (pkg == null) {
            WatsonLog.block(prompt, "$appName not installed")
            failOver(appName, prompt, "not installed")
            return
        }
        keepListening = true
        onKeepListening?.invoke(true)
        startProgress()
        logScreen(service, "handover start $appName")
        saveShot(service, "handover")
        val alreadyFront = !relaunch && RelayPlan.stillInApp(
            RelayPlan.frontPackage(service.activeWindowPackage().orEmpty(), service.foregroundPackage.orEmpty()), pkg
        )
        if (alreadyFront) {
            WatsonLog.step(prompt, "connected", "$appName already in front; not relaunched", true)
        } else if (launchApp?.invoke(pkg) != true) {
            stopProgress()
            WatsonLog.block(prompt, "could not open $appName")
            failOver(appName, prompt, "could not open")
            return
        }
        waitForApp10(app.name, pkg, prompt, 0, false)
    }

    private fun failOver(appName: String, prompt: String, reason: String) {
        stopProgress()
        if (!online()) {
            WatsonLog.block(prompt, "no internet during $appName")
            speak("blocked")
            return
        }
        val next = uk.pixelinteractor.app.research.AiApps.nextAfter(appName)
        if (next == null) {
            WatsonLog.block(prompt, "$appName failed: $reason")
            speak("blocked")
            return
        }
        WatsonLog.step(prompt, "connected", "$appName failed ($reason), trying ${next.name}", false)
        relayAi10(next.name, prompt)
    }

    private fun startProgress() {
        progressOn = true
        tickProgress()
    }

    private fun stopProgress() {
        progressOn = false
    }

    private fun tickProgress() {
        if (!progressOn) return
        onHaptic?.invoke("progress")
        try {
            uk.pixelinteractor.app.speech.Chime.ready()
        } catch (_: Exception) {
        }
        main.postDelayed({ tickProgress() }, 1200)
    }

    private fun logScreen(service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService, why: String) {
        val labels = service.nodes().map { it.label }.filter { it.isNotBlank() }.distinct().take(24).joinToString(" | ")
        WatsonLog.step("", "connected", "$why buttons: $labels", true)
    }

    private fun saveShot(service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService, tag: String) {
        service.takeScreenBitmap { bitmap, _ ->
            if (bitmap == null) return@takeScreenBitmap
            try {
                val dir = java.io.File(context.filesDir, "watson-shots").apply { mkdirs() }
                val file = java.io.File(dir, "watson-$tag-${System.currentTimeMillis()}.png")
                file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 80, it) }
                WatsonLog.screenshotNote(file.name)
            } catch (_: Exception) {
            }
        }
    }

    private fun waitForApp10(appName: String, pkg: String, prompt: String, attempt: Int, retriedBox: Boolean) {
        main.postDelayed({
            val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            val front = RelayPlan.frontPackage(service?.activeWindowPackage().orEmpty(), service?.foregroundPackage.orEmpty())
            if (service == null || !RelayPlan.stillInApp(front, pkg)) {
                if (attempt < 12) waitForApp10(appName, pkg, prompt, attempt + 1, retriedBox)
                else stuckHandover(appName, prompt, "app not in front")
                return@postDelayed
            }
            val screen = service.nodes().joinToString(" ") { it.label }.lowercase()
            if (looksBlocked(screen)) {
                stopProgress()
                logScreen(service, "error on screen")
                saveShot(service, "blocked")
                WatsonLog.block(prompt, "error appeared in $appName")
                speak("blocked")
                return@postDelayed
            }
            if (looksGrokSide(screen)) {
                failOver(appName, prompt, "Grok-side failure")
                return@postDelayed
            }
            val box = service.nodes().firstOrNull { node ->
                node.editable && !node.password && (node.node.packageName?.toString() == pkg || RelayPlan.isKeyboard(node.node.packageName?.toString().orEmpty()))
            }
            if (box == null) {
                if (!retriedBox && attempt >= 4) {
                    recoverInput(service)
                    main.postDelayed({ waitForApp10(appName, pkg, prompt, 0, true) }, 2000)
                    return@postDelayed
                }
                if (attempt < 12) waitForApp10(appName, pkg, prompt, attempt + 1, retriedBox)
                else stuckHandover(appName, prompt, "no input box")
                return@postDelayed
            }
            WatsonLog.step(prompt, "permitted", "input ready in $appName", true)
            val args = android.os.Bundle()
            args.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, prompt)
            val set = box.node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            if (!set) {
                if (attempt < 8) waitForApp10(appName, pkg, prompt, attempt + 1, retriedBox)
                else stuckHandover(appName, prompt, "could not type")
                return@postDelayed
            }
            WatsonLog.step(prompt, "typed", "typed into $appName", true)
            waitForSend10(appName, pkg, prompt, 0)
        }, 250)
    }

    private fun recoverInput(service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService) {
        val labels = service.nodes()
        val sidebar = labels.firstOrNull {
            it.label.contains("open sidebar", true) || it.label.contains("new chat", true) || it.label.equals("Back", true)
        }
        if (sidebar != null) {
            uk.pixelinteractor.app.a11y.NodeWalker.clickableSelfOrParent(sidebar.node)
                ?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
        } else {
            service.goBack()
        }
        logScreen(service, "recover input")
    }

    private fun stuckHandover(appName: String, prompt: String, reason: String) {
        stopProgress()
        heldHandover = prompt
        live = live.copy(stuck = true)
        WatsonLog.block(prompt, "stuck: $reason")
        saveShot(uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance ?: return, "stuck")
        speak("I am stuck. Set up the window with your screen reader, then say ready.")
    }

    private fun looksBlocked(screen: String): Boolean =
        listOf("something went wrong", "unable to", "try again later", "captcha").any { screen.contains(it) }

    private fun looksGrokSide(screen: String): Boolean =
        listOf("sign in", "log in", "rate limit", "limit reached", "you've reached", "not available").any { screen.contains(it) }

    private fun waitForSend10(appName: String, pkg: String, prompt: String, attempt: Int) {
        main.postDelayed({
            val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            if (service == null) {
                stopProgress()
                speak("blocked")
                return@postDelayed
            }
            val send = service.nodes().firstOrNull { node ->
                RelayPlan.sendLabel(node.label) && node.node.packageName?.toString() == pkg
            }
            val target = send?.let { uk.pixelinteractor.app.a11y.NodeWalker.clickableSelfOrParent(it.node) }
            val clicked = target?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true
            if (!clicked) {
                if (attempt < 10) waitForSend10(appName, pkg, prompt, attempt + 1)
                else {
                    failOver(appName, prompt, "send button not found")
                }
                return@postDelayed
            }
            onHaptic?.invoke("sent")
            WatsonLog.step(prompt, "passed", "sent to $appName", true)
            replyBaseline = service.nodes().filter { !it.password }.map { it.label }.filter { it.length > 20 }.joinToString("\n")
            watchReply10(appName, pkg, prompt, "", 0, 0)
        }, 300)
    }

    private fun watchReply10(appName: String, pkg: String, prompt: String, previous: String, stable: Int, attempts: Int) {
        main.postDelayed({
            val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            if (service == null) {
                stopProgress()
                speak("blocked")
                return@postDelayed
            }
            val screen = service.nodes().joinToString(" ") { it.label }.lowercase()
            if (looksBlocked(screen)) {
                stopProgress()
                logScreen(service, "error while waiting")
                saveShot(service, "reply-blocked")
                WatsonLog.block(prompt, "error while waiting for $appName")
                speak("blocked")
                return@postDelayed
            }
            val visible = service.nodes().filter { !it.password }.map { it.label }.filter { it.length > 20 }.joinToString("\n")
            val nextStable = if (visible == previous) stable + 1 else 0
            val fresh = AnswerCapture.usable(visible, prompt, "")
            if (nextStable >= 2 && fresh != null && fresh != replyBaseline) {
                stopProgress()
                extra.lastReply = fresh
                try {
                    java.io.File(context.filesDir, "watson_last_answer.txt").writeText(fresh)
                } catch (_: Exception) {
                }
                if (grokCollectPending) {
                    grokCollectPending = false
                    collectAnswerToWorkingBox(appName, prompt, fresh)
                }
                WatsonLog.step(prompt, "report received", "$appName replied", true)
                speak("$appName has given a message.")
                speak(fresh.take(1200))
                return@postDelayed
            }
            if (attempts >= 100) {
                stopProgress()
                WatsonLog.step(prompt, "report received", "no answer from $appName", false)
                speak("There is no answer.")
                return@postDelayed
            }
            watchReply10(appName, pkg, prompt, visible, nextStable, attempts + 1)
        }, 500)
    }

    private fun collectAnswerToWorkingBox(appName: String, prompt: String, answer: String) {
        try {
            val links = SagePlan.referenceLinks(answer)
            extra.boxes.add(
                "working",
                uk.pixelinteractor.app.research.BoxStore.Item(
                    title = "$appName: " + prompt.take(60),
                    text = answer,
                    source = appName,
                    topic = prompt.take(60),
                    why = "answer collected from $appName",
                    link = links.firstOrNull().orEmpty()
                )
            )
            links.forEach { link ->
                extra.boxes.add(
                    "working",
                    uk.pixelinteractor.app.research.BoxStore.Item(
                        title = link,
                        text = link,
                        source = appName,
                        topic = prompt.take(60),
                        why = "reference link from $appName",
                        link = link
                    )
                )
            }
            WatsonLog.step(prompt, "report received", "saved $appName answer and " + links.size + " links to the working box", true)
            speak("Saved the answer and " + links.size + " reference links to the working box.")
        } catch (e: Exception) {
            WatsonLog.block(prompt, "working box save failed: " + (e.message ?: ""))
        }
    }

    private fun findAiPackage(app: uk.pixelinteractor.app.research.AiApps.App): String? {
        app.packages.firstOrNull { name ->
            try {
                context.packageManager.getLaunchIntentForPackage(name) != null
            } catch (_: Exception) {
                false
            }
        }?.let { return it }
        return try {
            context.packageManager.getInstalledApplications(0).firstOrNull { info ->
                val label = context.packageManager.getApplicationLabel(info).toString()
                label.equals(app.name, true) || label.contains(app.name, true)
            }?.packageName
        } catch (_: Exception) {
            null
        }
    }

    private fun waitForApp(appName: String, pkg: String, prompt: String, attempt: Int) {
        main.postDelayed({
            val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            val front = RelayPlan.frontPackage(service?.activeWindowPackage().orEmpty(), service?.foregroundPackage.orEmpty())
            if (service == null || !RelayPlan.stillInApp(front, pkg)) {
                if (attempt < 10) waitForApp(appName, pkg, prompt, attempt + 1)
                else {
                    clipboard?.invoke(prompt)
                    speak("I could not get $appName in front. The prompt is on the clipboard. Say bring this back after you send it.")
                }
                return@postDelayed
            }
            val box = service.nodes().firstOrNull { node ->
                node.editable && !node.password && (node.node.packageName?.toString() == pkg || RelayPlan.isKeyboard(node.node.packageName?.toString().orEmpty()))
            }
            if (box == null) {
                if (attempt < 12) waitForApp(appName, pkg, prompt, attempt + 1)
                else {
                    clipboard?.invoke(prompt)
                    speak("I found $appName but not its input. The prompt is on the clipboard.")
                }
                return@postDelayed
            }
            val args = android.os.Bundle()
            args.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, prompt)
            val set = box.node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            if (!set) {
                if (attempt < 12) waitForApp(appName, pkg, prompt, attempt + 1)
                else speak("I could not put the prompt into $appName.")
                return@postDelayed
            }
            waitForSend(appName, pkg, prompt, 0)
        }, 700)
    }

    private fun waitForSend(appName: String, pkg: String, prompt: String, attempt: Int) {
        main.postDelayed({
            val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            if (service == null) {
                speak("Watson accessibility is off.")
                return@postDelayed
            }
            val send = service.nodes().firstOrNull { RelayPlan.sendLabel(it.label) }
            val target = send?.let { uk.pixelinteractor.app.a11y.NodeWalker.clickableSelfOrParent(it.node) }
            val clicked = target?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true
            if (!clicked) {
                if (attempt < 8) waitForSend(appName, pkg, prompt, attempt + 1)
                else {
                    clipboard?.invoke(prompt)
                    speak("The prompt is in $appName, but I could not press send. The prompt is on the clipboard.")
                }
                return@postDelayed
            }
            onHaptic?.invoke("sent")
            speak("Sent to $appName.")
            replyBaseline = service.nodes().filter { !it.password }.map { it.label }.filter { it.length > 20 }.joinToString("\n")
            watchReply(appName, pkg, "", 0, 0)
        }, 500)
    }

    private fun watchReply(appName: String, pkg: String, previous: String, stable: Int, attempts: Int) {
        main.postDelayed({
            val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance ?: return@postDelayed
            val front = RelayPlan.frontPackage(service.activeWindowPackage(), service.foregroundPackage)
            val visible = service.nodes().filter { !it.password }.map { it.label }.filter { it.length > 20 }.joinToString("\n")
            val nextStable = if (visible == previous) stable + 1 else 0
            val decision = RelayPlan.watch(visible, previous.ifBlank { visible }, extra.lastPrompt, replyBaseline, nextStable, attempts, RelayPlan.stillInApp(front, pkg))
            if (decision.announce) {
                extra.lastReply = AnswerCapture.usable(visible, extra.lastPrompt, "") ?: visible
                onHaptic?.invoke("answer")
                speak("The $appName answer is ready. Say bring this back.")
                return@postDelayed
            }
            if (decision.giveUp) {
                speak(decision.spoken)
                return@postDelayed
            }
            watchReply(appName, pkg, visible, nextStable, attempts + 1)
        }, 1500)
    }

    private fun bringBackReply() {
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
        if (service == null) {
            speak("Watson accessibility is off. Copy the answer, then say bring this back.")
            return
        }
        clipboardBefore = readClipboard?.invoke().orEmpty()
        val labels = service.nodes().map { it.label }
        val copyAt = RelayPlan.copyIndex(labels)
        if (copyAt >= 0) {
            val copy = service.nodes().getOrNull(copyAt)
            val target = copy?.let { uk.pixelinteractor.app.a11y.NodeWalker.clickableSelfOrParent(it.node) }
            target?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
        }
        val visible = service.nodes().filter { !it.password }.map { it.label }.filter { it.length > 20 }.joinToString("\n")
        if (!returnToWatson()) return
        readAnswer(visible, 0)
    }

    private fun readAnswer(visible: String, attempt: Int) {
        main.postDelayed({
            val clip = readClipboard?.invoke().orEmpty()
            val chosen = RelayPlan.chooseAnswer(clip, visible, extra.lastReply, extra.lastPrompt, clipboardBefore)
            if (chosen == null && attempt < 5) {
                readAnswer(visible, attempt + 1)
                return@postDelayed
            }
            if (chosen == null) {
                speak("I did not get a new answer. I will not save the question or an old clipboard.")
                return@postDelayed
            }
            speak(extra.absorbReply(chosen, clipboardBefore))
            onHaptic?.invoke("back")
        }, 400)
    }

    private fun returnToWatson(): Boolean {
        val launched = bringWatson?.invoke() == true ||
            uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.bringWatson() == true
        if (!launched) speak("I could not bring Watson forward. Open Watson from the notification or the home screen.")
        return launched
    }

    private fun runPhone(command: String): String {
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
            ?: return "Watson accessibility is off. Turn it on in accessibility settings."
        val lower = command.lowercase()
        val nodes = service.nodes().filter { !it.password && (it.clickable || it.editable || it.label.isNotBlank()) }
        val front = RelayPlan.frontPackage(service.activeWindowPackage(), service.foregroundPackage)
        if (front != lastPhonePackage || nodes.size != extra.lastPhoneCount) {
            extra.phoneCursor = 0
            lastPhonePackage = front
            extra.lastPhoneCount = nodes.size
        }
        if (lower.startsWith("open ")) {
            val name = command.removePrefix("open ").trim()
            val apps = context.packageManager.getInstalledApplications(0)
            val match = apps.firstOrNull {
                context.packageManager.getApplicationLabel(it).toString().equals(name, true)
            }
            val launch = match?.let { context.packageManager.getLaunchIntentForPackage(it.packageName) }
            if (launch != null) {
                context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                return "Opening $name."
            }
            return service.tapNamed(name, false)
        }
        if (lower == "go back") {
            service.goBack()
            return "Going back."
        }
        if (lower == "go home") {
            service.goHome()
            return "Going home."
        }
        if (lower == "where am I" || lower == "where am i") {
            val pkg = service.foregroundPackage
            val label = try {
                context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                pkg
            }
            return label.ifBlank { "I cannot tell which app is in front." }
        }
        refreshBook(service)
        val book = extra.controlBook
        if (lower in setOf("list controls", "all controls", "talk controls", "controls", "let's talk about the controls", "lets talk about the controls")) {
            extra.listingControls = true
            extra.lastList = "controls"
            extra.showAllControls = lower == "all controls"
            extra.controlOffset = 0
            extra.controlBook = book.copy(
                entries = snapshotEntries(service),
                offset = 0,
                showAll = extra.showAllControls,
                verbose = lower != "list controls" && lower != "all controls",
                screenWidth = service.resources.displayMetrics.widthPixels,
                screenHeight = service.resources.displayMetrics.heightPixels
            )
            return uk.pixelinteractor.app.research.ControlBook.speakBatch(extra.controlBook)
        }
        if (extra.listingControls && (lower == "more" || lower == "next")) {
            extra.controlOffset += 8
            extra.controlBook = extra.controlBook.copy(offset = extra.controlOffset)
            return uk.pixelinteractor.app.research.ControlBook.speakBatch(extra.controlBook)
        }
        if (extra.listingControls && lower == "first") {
            extra.controlOffset = 0
            extra.controlBook = extra.controlBook.copy(offset = 0)
            return uk.pixelinteractor.app.research.ControlBook.speakBatch(extra.controlBook)
        }
        if (lower.startsWith("what is ")) {
            val n = uk.pixelinteractor.app.scout.PlaylistName.number(lower.removePrefix("what is ").trim())
            val control = n?.let { uk.pixelinteractor.app.research.ControlBook.byNumber(book, it) }
            return if (control == null) "I'm not sure." else uk.pixelinteractor.app.research.ControlBook.verboseLine(control, book.screenWidth, book.screenHeight)
        }
        if (lower == "next control" || lower == "previous control" || lower == "what is this" || (!extra.listingControls && (lower == "next" || lower == "previous"))) {
            if (lower == "next" || lower == "next control") extra.phoneCursor = (extra.phoneCursor + 1).coerceAtMost((book.entries.size - 1).coerceAtLeast(0))
            if (lower == "previous" || lower == "previous control") extra.phoneCursor = (extra.phoneCursor - 1).coerceAtLeast(0)
            val control = book.entries.getOrNull(extra.phoneCursor) ?: return "I cannot see a control."
            onHaptic?.invoke("control:${control.kind}")
            return uk.pixelinteractor.app.research.ControlBook.verboseLine(control, book.screenWidth, book.screenHeight)
        }
        if (lower == "tap" || lower.startsWith("tap ") || uk.pixelinteractor.app.scout.PlaylistName.number(lower) != null) {
            val current = snapshotEntries(service)
            val tap = PhoneControl.confirmSame(book, current, command, extra.phoneCursor)
            val held = tap.entry ?: return tap.reason.ifBlank { "I cannot see that control." }
            extra.justConfirmed = false
            extra.usedControlKeys += held.key
            extra.phoneCursor = (held.number - 1).coerceAtLeast(0)
            if (held.kind == "text") {
                val x = ((held.left + held.right) / 2).toFloat()
                val y = ((held.top + held.bottom) / 2).toFloat()
                return if (service.tapAt(x, y)) "Tapped ${held.name}." else "I could not tap ${held.name}."
            }
            val node = nodeFor(service, held) ?: return "I cannot find control ${held.number}, ${held.name}, any more. I will not tap something else."
            return service.tapNode(node)
        }
        if (lower.startsWith("type ") || lower.startsWith("edit ")) {
            val append = lower.startsWith("edit ") && lower.contains(" add ")
            val rest = command.substringAfter(" ").trim()
            val named = Regex("""(?i)^(?:in|into|on)\s+(.+?)\s+(.+)$""").find(rest)
            val fieldSpoken = named?.groupValues?.get(1).orEmpty()
            val value = (named?.groupValues?.get(2) ?: rest).removePrefix("add ").trim()
            val fields = book.entries.filter { it.kind == "text box" }
            val field = when {
                fieldSpoken.isNotBlank() -> uk.pixelinteractor.app.research.ControlBook.fieldTarget(book, fieldSpoken)
                book.entries.getOrNull(extra.phoneCursor)?.kind == "text box" -> book.entries[extra.phoneCursor]
                fields.size == 1 -> fields.first()
                fields.size > 1 -> return "Which field? Say the name or number."
                else -> null
            } ?: return "I cannot find that text field."
            val node = nodeFor(service, field) ?: return "I cannot find ${field.name} any more."
            return if (service.enterText(node.node, value, append)) "Entered the text in ${field.name}."
            else "I could not enter text in ${field.name}."
        }
        if (lower in setOf("scroll down", "scroll up", "swipe left", "swipe right", "swipe up", "swipe down", "page up", "page down")) {
            val dir = when (lower) {
                "scroll up", "swipe up", "page up" -> "up"
                "swipe left" -> "left"
                "swipe right" -> "right"
                else -> "down"
            }
            service.swipeDir(dir)
            return "Moved $dir."
        }
        if (lower == "jump to top" || lower == "top") {
            repeat(8) { service.swipeDir("up") }
            val first = snapshotEntries(service).firstOrNull()?.name.orEmpty()
            return if (first.isNotBlank()) "Moved toward the top. First control is $first." else "I tried to move to the top."
        }
        if (lower == "jump to bottom" || lower == "bottom") {
            repeat(8) { service.swipeDir("down") }
            val last = snapshotEntries(service).lastOrNull()?.name.orEmpty()
            return if (last.isNotBlank()) "Moved toward the bottom. Last control is $last." else "I tried to move to the bottom."
        }
        if (lower.startsWith("select ") || lower.startsWith("toggle ")) {
            val name = command.substringAfter(" ").trim()
            val current = snapshotEntries(service)
            val tap = PhoneControl.confirmSame(book, current, "tap $name")
            val held = tap.entry ?: return tap.reason.ifBlank { "I'm not sure." }
            val node = nodeFor(service, held) ?: return "I cannot find ${held.name} any more. I will not tap something else."
            extra.usedControlKeys += held.key
            return service.tapNode(node)
        }
        if (lower.startsWith("adjust ") || lower.contains(" slider")) {
            val slider = book.entries.firstOrNull { it.kind == "slider" } ?: return "I cannot find a slider."
            val node = nodeFor(service, slider) ?: return "I cannot find the slider any more."
            val down = lower.contains("down") || lower.contains("decrease") || lower.contains("lower")
            node.node.performAction(
                if (down) android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                else android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            )
            return "Adjusted ${slider.name}."
        }
        if (lower.startsWith("find ") || lower.startsWith("find the word ")) {
            val word = command.substringAfter(" ").removePrefix("the word ").trim()
            val hit = nodes.firstOrNull { it.label.contains(word, true) } ?: return "I cannot find $word on this screen."
            return "Found ${fieldName(hit)}."
        }
        if (lower == "main content" || lower == "start at the main content") {
            val main = nodes.firstOrNull { it.heading } ?: nodes.firstOrNull { !it.label.contains("menu", true) && !it.label.contains("footer", true) }
            return if (main == null) "I cannot see the main content." else "Main content: ${fieldName(main)}."
        }
        if (lower.startsWith("first level ") || lower.startsWith("move to level ") || lower.startsWith("change to level ")) {
            val level = uk.pixelinteractor.app.scout.PlaylistName.number(lower.filter { it.isDigit() || it == ' ' }.trim().split(" ").firstOrNull().orEmpty())
                ?: Regex("""level (\w+)""").find(lower)?.groupValues?.get(1)?.let { uk.pixelinteractor.app.scout.PlaylistName.number(it) }
            val wanted = level ?: 0
            val heads = service.nodes().filter { it.heading }
            val leveled = heads.map { it to headingLevelOf(it) }
            if (heads.isEmpty()) return "I cannot see a heading."
            if (wanted > 0 && leveled.all { it.second == 0 }) {
                extra.headingLevel = 0
                return "This app did not expose a heading level. ${fieldName(heads.first())}"
            }
            val hit = leveled.firstOrNull { wanted == 0 || it.second == wanted }?.first
                ?: return "There is no level $wanted heading."
            extra.headingLevel = wanted
            extra.phoneCursor = service.nodes().indexOf(hit).coerceAtLeast(0)
            return "Heading: ${fieldName(hit)}${if (headingLevelOf(hit) > 0) ", level ${headingLevelOf(hit)}" else ""}."
        }
        if (lower == "list headings") {
            val heads = service.nodes().filter { it.heading }.take(8)
            return if (heads.isEmpty()) "I cannot see headings." else heads.mapIndexed { i, n -> "${i + 1}. ${fieldName(n)}" }.joinToString(". ")
        }
        if (lower == "recent apps" || lower == "app switcher") {
            return "That is parked."
        }
        if (lower == "previous app") {
            val prev = extra.recentApps.dropLast(1).lastOrNull() ?: return "I do not have a previous app."
            return runMoveTo(MoveTo.Target("app", prev))
        }
        if (lower.startsWith("close ") && lower != "close this app") {
            service.openRecents()
            val name = command.removePrefix("close ").trim()
            val card = service.nodes().firstOrNull { fieldName(it).contains(name, true) } ?: return "I cannot find $name in recent apps."
            val closed = card.node.actionList.any { it.label?.toString()?.contains("Close", true) == true && card.node.performAction(it.id) }
            return if (closed) "Closed $name." else "I could not close $name."
        }
        if (lower == "ocr this" || lower == "scan this screen") {
            return "That is parked."
        }
        if (lower == "read the screen") {
            val focused = service.nodes().firstOrNull { it.node.isAccessibilityFocused }?.label
            return focused?.ifBlank { null } ?: service.visibleText().take(400).ifBlank { "I cannot read the screen." }
        }
        if (false && (lower == "ocr this" || lower == "scan this screen")) {
            service.captureAndRead { lines ->
                val entries = lines.mapIndexed { index, line ->
                    uk.pixelinteractor.app.research.ControlBook.Entry(
                        index + 1, line.text, "text", "ocr|$index|${line.left}|${line.top}", "", line.text,
                        line.left, line.top, line.right, line.bottom, action = "This is recognised text."
                    )
                }
                extra.controlBook = extra.controlBook.copy(entries = uk.pixelinteractor.app.research.ControlBook.build(entries))
                extra.lastList = "controls"
                extra.listingControls = true
                speak(uk.pixelinteractor.app.research.ControlBook.speakBatch(extra.controlBook))
            }
            return "Reading the screen."
        }
        if (lower == "i'm going to help you with talkback" || lower == "im going to help you with talkback" || lower == "let's explore more controls" || lower == "lets explore more controls") {
            return "That is parked."
        }
        if (lower == "done exploring") {
            extra.talkBackLearning = false
            extra.controlBook = extra.controlBook.copy(entries = snapshotEntries(service))
            saveMap(service)
            return "Finished exploring. I have ${extra.learnedControls.size} controls."
        }
        if (lower.startsWith("i think this is ")) {
            extra.controlGuess = lower.removePrefix("i think this is ").trim()
            return "I will treat this control as ${extra.controlGuess}."
        }
        if (lower == "play") {
            return service.tapNamed("Play", false)
        }
        if (false && lower.startsWith("play ") && extra.boxes.list("media").isNotEmpty()) {
            val item = MediaPlay.match(extra.boxes.list("media"), command.removePrefix("play ").trim(), extra.folders.current)
                ?: return "I cannot find that in the media box."
            val online = try {
                val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                cm.activeNetwork != null
            } catch (_: Exception) { true }
            val plan = MediaPlay.plan(item, online)
            if (plan.kind == "youtube" || plan.kind == "youtube-downloads") {
                launchApp?.invoke("com.google.android.youtube")
                if (plan.kind == "youtube" && plan.url.isNotBlank()) {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(plan.url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    service.tapNamed("Downloads", false)
                    service.tapNamed(plan.title, false)
                }
            }
            return plan.spoken
        }
        if (lower.startsWith("download ")) {
            return runDownload(command)
        }
        if (lower == "recent apps" || lower == "app switcher") {
            service.openRecents()
            extra.switcherCards = service.nodes().map { fieldName(it) }.filter { name ->
                name.isNotBlank() && !name.contains("thumbnail", true) && !name.contains("screenshot", true)
            }.distinct()
            extra.lastList = "switcher"
            extra.listingControls = true
            return if (extra.switcherCards.isEmpty()) "The app switcher is open, but I cannot read the cards."
            else extra.switcherCards.mapIndexed { i, name -> "${i + 1}. $name" }.joinToString(". ")
        }
        if (lower == "next heading" || lower == "next link") {
            val wantHeading = lower.contains("heading")
            val hit = nodes.drop(extra.phoneCursor + 1).firstOrNull { if (wantHeading) it.heading else it.clickable }
                ?: return "There is no next ${if (wantHeading) "heading" else "link"}."
            extra.phoneCursor = nodes.indexOf(hit)
            return fieldName(hit)
        }
        return "Phone navigation heard $command."
    }

    private fun fieldName(node: uk.pixelinteractor.app.a11y.ScreenNode): String {
        return uk.pixelinteractor.app.research.ControlList.fieldName(
            node.node.text?.toString().orEmpty(),
            node.node.hintText?.toString().orEmpty(),
            node.node.contentDescription?.toString().orEmpty(),
            node.node.labeledBy?.let { uk.pixelinteractor.app.a11y.NodeWalker.labelOf(it) }.orEmpty(),
            node.label,
            node.viewId
        )
    }

    private fun snapshotEntries(service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService): List<uk.pixelinteractor.app.research.ControlBook.Entry> {
        val metrics = service.resources.displayMetrics
        val raw = service.nodes().filter { it.visible && !it.password && (it.clickable || it.editable || it.checkable || !it.enabled) }.map { node ->
            val kind = when {
                node.className.contains("SeekBar", true) || node.className.contains("slider", true) -> "slider"
                node.editable -> "text box"
                node.checkable -> "switch"
                node.heading -> "heading"
                node.className.contains("Button", true) -> "button"
                node.className.contains("Link", true) || uk.pixelinteractor.app.a11y.NodeWalker.destinationOf(node.node).isNotBlank() -> "link"
                else -> uk.pixelinteractor.app.research.PhoneNav.kindOf(node.className, node.editable, node.clickable)
            }
            val name = fieldName(node)
            uk.pixelinteractor.app.research.ControlBook.Entry(
                number = 0,
                name = name,
                kind = kind,
                key = uk.pixelinteractor.app.research.ControlBook.keyOf(node.viewId, node.label, node.bounds.left, node.bounds.top, node.bounds.right, node.bounds.bottom),
                viewId = node.viewId,
                label = node.label,
                left = node.bounds.left,
                top = node.bounds.top,
                right = node.bounds.right,
                bottom = node.bounds.bottom,
                destination = uk.pixelinteractor.app.a11y.NodeWalker.destinationOf(node.node),
                state = if (node.checkable) "tick box" else "",
                action = when (kind) {
                    "slider" -> "This is a slider adjustment."
                    "switch" -> "This is a switch."
                    "text box" -> "This is a text field."
                    else -> if (!node.enabled) "This cannot be used." else "This can be tapped."
                },
                relevant = !name.contains("menu", true) && !name.contains("advert", true) && !name.contains("footer", true),
                enabled = node.enabled
            )
        }
        return uk.pixelinteractor.app.research.ControlBook.markUsed(
            uk.pixelinteractor.app.research.ControlBook.build(raw),
            extra.usedControlKeys
        )
    }

    private fun refreshBook(service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService) {
        val metrics = service.resources.displayMetrics
        val current = snapshotEntries(service)
        extra.controlBook = if (extra.controlBook.entries.isEmpty()) {
            extra.controlBook.copy(
                entries = current,
                screenWidth = metrics.widthPixels,
                screenHeight = metrics.heightPixels
            )
        } else {
            extra.controlBook.copy(
                entries = uk.pixelinteractor.app.research.ControlBook.keepNumbers(extra.controlBook.entries, current),
                screenWidth = metrics.widthPixels,
                screenHeight = metrics.heightPixels
            )
        }
    }

    private fun nodeFor(
        service: uk.pixelinteractor.app.a11y.WatsonAccessibilityService,
        held: uk.pixelinteractor.app.research.ControlBook.Entry
    ): uk.pixelinteractor.app.a11y.ScreenNode? {
        val nodes = service.nodes()
        nodes.firstOrNull {
            uk.pixelinteractor.app.research.ControlBook.keyOf(it.viewId, it.label, it.bounds.left, it.bounds.top, it.bounds.right, it.bounds.bottom) == held.key
        }?.let { return it }
        nodes.firstOrNull { it.viewId.isNotBlank() && it.viewId == held.viewId && it.label.equals(held.label, true) }?.let { return it }
        return nodes.firstOrNull {
            it.label.equals(held.label, true) &&
                kotlin.math.abs(it.bounds.left - held.left) < 24 &&
                kotlin.math.abs(it.bounds.top - held.top) < 24
        }
    }

    private fun runMoveTo(target: MoveTo.Target): String {
        val name = MoveTo.cleanAppName(target.name)
        if (target.kind == "app" || target.kind == "tab") {
            val apps = context.packageManager.getInstalledApplications(0)
            val match = apps.firstOrNull {
                MoveTo.cleanAppName(context.packageManager.getApplicationLabel(it).toString()) == name ||
                    context.packageManager.getApplicationLabel(it).toString().contains(target.name, true)
            }
            val ai = uk.pixelinteractor.app.research.AiApps.order.firstOrNull { it.name.equals(target.name, true) }
            val pkg = match?.packageName ?: ai?.packages?.firstOrNull()
            if (pkg != null) {
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    val front = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.activeWindowPackage().orEmpty()
                    return if (front.isBlank() || front == pkg || front.contains(pkg.substringAfterLast('.'))) "Moved to ${target.name}."
                    else "I opened ${target.name}, but I cannot yet confirm it is in front."
                }
                return "I could not open ${target.name}."
            }
        }
        val service = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance
        if (target.kind == "tab" && service != null) {
            val tab = service.nodes().firstOrNull { it.label.contains(target.name, true) }
                ?: return "I cannot find the ${target.name} tab."
            val tapped = service.tapNode(tab)
            return if (tapped.startsWith("Tapped")) "Moved to the ${target.name} tab." else "I could not open the ${target.name} tab."
        }
        if (target.kind == "page" && service != null) {
            service.goHome()
            val next = target.name.contains("next") || target.name == "2"
            service.swipeHome(next)
            return "Moved to the ${target.name} home screen page."
        }
        return "I could not find ${target.name}."
    }

    private fun handleDragon(cleaned: String, spoken: Boolean): Boolean {
        val heard = if (spoken) {
            uk.pixelinteractor.app.scout.LoopEntry.spoken(
                loop, cleaned, listMode == "results", mediaPlaying, System.currentTimeMillis() < expectedUntil
            )
        } else {
            uk.pixelinteractor.app.scout.LoopEntry.typed(loop, cleaned, listMode == "results")
        }
        onDictating?.invoke(loop.dictating())
        if (!heard.accepted) {
            if (spoken) speak(AskRoute.heardBack(cleaned))
            return spoken
        }
        val turns = heard.turns.ifEmpty { listOf(heard.turn) }
        turns.dropLast(1).forEach { early ->
            if (early.speak.isNotBlank()) speak(early.speak)
        }
        val turn = turns.last()
        if (turn.speak.isNotBlank()) speak(turn.speak)
        return when (turn.kind) {
            uk.pixelinteractor.app.scout.LoopDictation.Kind.IGNORE -> true
            uk.pixelinteractor.app.scout.LoopDictation.Kind.SPEAK,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.GREET,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.DISCARD -> true
            uk.pixelinteractor.app.scout.LoopDictation.Kind.NOTE -> {
                remember(turn.text)
                dayResearch.add("note", currentTopic, turn.text)
                true
            }
            uk.pixelinteractor.app.scout.LoopDictation.Kind.SEARCH,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.NEWS,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.ENTERTAINMENT,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.CURATOR -> {
                runDragonSearch(turn)
                true
            }
            uk.pixelinteractor.app.scout.LoopDictation.Kind.REFINE,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.IMMEDIATE -> {
                refineLast(turn.text)
                true
            }
            uk.pixelinteractor.app.scout.LoopDictation.Kind.COMMAND -> false
        }
    }

    fun submitRequest() {
        val turn = loop.submitTyped()
        onDictating?.invoke(loop.dictating())
        if (turn.speak.isNotBlank()) speak(turn.speak)
        when (turn.kind) {
            uk.pixelinteractor.app.scout.LoopDictation.Kind.SEARCH,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.NEWS,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.ENTERTAINMENT,
            uk.pixelinteractor.app.scout.LoopDictation.Kind.CURATOR -> runDragonSearch(turn)
            uk.pixelinteractor.app.scout.LoopDictation.Kind.NOTE -> remember(turn.text)
            uk.pixelinteractor.app.scout.LoopDictation.Kind.REFINE -> refineLast(turn.text)
            else -> if (turn.kind == uk.pixelinteractor.app.scout.LoopDictation.Kind.IGNORE) speak("There is no request waiting.")
        }
    }

    fun discardRequest() {
        val turn = loop.discardTyped()
        onDictating?.invoke(loop.dictating())
        if (turn.speak.isNotBlank()) speak(turn.speak)
    }

    private fun runDragonSearch(turn: uk.pixelinteractor.app.scout.LoopDictation.Turn) {
        lengthyOn = turn.lengthy || lengthyOn
        if (turn.kind == uk.pixelinteractor.app.scout.LoopDictation.Kind.CURATOR) {
            val topics = uk.pixelinteractor.app.scout.LoopGate.splitCurator(turn.text)
            loopItems = topics.map { uk.pixelinteractor.app.scout.LoopGate.Item(it, "", emptyList(), false) }
            loopIndex = 0
            loopGroups = mutableListOf()
            loopNews = false
            loopBatch = loopItems.size > 1
            speak("Searching ${loopItems.size} items: ${topics.joinToString(", ")}.")
            startLoopItem()
            return
        }
        val built = uk.pixelinteractor.app.scout.SearchQuery.build(
            turn.text,
            preference = turn.preference.ifBlank { loop.preference },
            news = turn.news
        )
        lastBuilt = built
        lastRestrictive = built.restrictive
        shortRetry = turn.short && built.restrictive
        currentTopic = built.topic.ifBlank { built.spoken }
        lastPlainTopic = currentTopic
        loopNews = turn.news
        dayResearch.add("question", currentTopic, built.spoken)
        speak("Searching for ${built.spoken.ifBlank { built.query }}.")
        cancelSerp()
        scoutPlain(built.query, googleOnly = true)
    }

    private fun refineLast(operator: String) {
        val last = lastBuilt
        if (last == null) {
            speak("There is no last search to refine.")
            return
        }
        val built = if (uk.pixelinteractor.app.scout.SearchQuery.isImmediateRefine(operator) &&
            uk.pixelinteractor.app.scout.LoopPunct.normal(operator) == "make it exact"
        ) {
            uk.pixelinteractor.app.scout.SearchQuery.makeExact(last)
        } else {
            uk.pixelinteractor.app.scout.SearchQuery.build(
                last.topic + " " + operator,
                preference = loop.preference,
                news = last.news,
                lastQuery = last.topic
            )
        }
        lastBuilt = built
        speak("Searching for ${built.spoken.ifBlank { built.query }}.")
        scoutPlain(built.query, googleOnly = true)
    }

    private fun handleLoop(text: String, spoken: Boolean): Boolean? {
        val lower = text.lowercase().trim()
        if (lower == "use google" || lower == "try again") {
            if (lastPlainTopic.isNotBlank()) scoutPlain(lastPlainTopic, googleOnly = true)
            else speak("There is no last search to rerun.")
            return true
        }
        if (lower == "use mojeek") {
            if (lastPlainTopic.isNotBlank()) scoutPlain(lastPlainTopic, googleOnly = false, engine = "Mojeek")
            else speak("There is no last search to rerun.")
            return true
        }
        if (handleDocuments(lower, text)) return true
        if (handleLengthy(lower, text)) return true
        if (lower == "back to research" || (mediaPlaying && lower.startsWith("search"))) {
            mediaPlaying = false
            driver.eval(PageScripts.media("pause")) { }
            restoreResearch()
            return true
        }
        if (handlePlaylist(text)) return true
        if (lower.startsWith("find ") && lower.contains("youtube")) {
            findYoutube(lower.removePrefix("find ").substringBefore(" on youtube").removeSuffix(" youtube").trim())
            return true
        }
        if (lower.startsWith("play ") && lower.contains("youtube")) {
            playYoutube(lower.substringAfter("play ").substringBefore(" on youtube").trim())
            return true
        }
        if (lower == "pause") {
            mediaPlaying = false
            driver.eval(PageScripts.media("pause")) { speak("Paused.") }
            return true
        }
        if (lower == "resume" || lower == "play") {
            driver.eval(PageScripts.media("play")) { speak("Playing.") }
            mediaPlaying = true
            return true
        }
        if (lower == "add to playlist") {
            if (lastYoutubeUrl.isBlank()) speak("Nothing is playing to add.")
            else {
                val id = uk.pixelinteractor.app.youtube.YouTubeLinks.videoUrl(lastYoutubeUrl)?.substringAfter("v=") ?: lastYoutubeUrl
                playlists.add("Watson", uk.pixelinteractor.app.research.PlaylistStore.Item(lastYoutubeTitle.ifBlank { "Track" }, lastYoutubeUrl, id))
                speak("Added to the playlist.")
            }
            return true
        }
        if (lower == "play playlist") {
            val list = playlists.find("Watson")
            if (list == null || list.items.isEmpty()) speak("The playlist is empty.")
            else {
                playlistQueue = list.items
                playlistAt = 0
                openMedia(playlistQueue.first().url, playlistQueue.first().title)
            }
            return true
        }
        if (lower == "next track") {
            if (playlistQueue.isEmpty()) speak("No playlist is playing.")
            else if (playlistAt >= playlistQueue.lastIndex) speak("That is the end of the playlist.")
            else {
                playlistAt += 1
                openMedia(watchUrl(playlistQueue[playlistAt].url), playlistQueue[playlistAt].title)
            }
            return true
        }
        if (uk.pixelinteractor.app.scout.LoopGate.isShortCommand(text)) return null
        val expected = System.currentTimeMillis() < expectedUntil
        val request = uk.pixelinteractor.app.scout.LoopGate.parse(text, expected && uk.pixelinteractor.app.scout.LoopGate.opener(text) == null)
        if (request != null && request.items.isNotEmpty() && (uk.pixelinteractor.app.scout.LoopGate.opener(text) != null || expected)) {
            speak(uk.pixelinteractor.app.scout.LoopGate.spokenList(request))
            loopItems = request.items
            loopIndex = 0
            loopGroups = mutableListOf()
            loopNews = request.news
            loopBatch = request.items.size > 1
            if (loopBatch) {
                background {
                    val hint = try {
                        uk.pixelinteractor.app.net.PageFetch.get(ResearchSearch.googleUrl("${request.items.first().topic} recommended sites")).text
                    } catch (_: Exception) {
                        ""
                    }
                    uk.pixelinteractor.app.scout.PortalGroups.boostFromText(hint)
                }
            }
            startLoopItem()
            return true
        }
        return null
    }

    private fun startLoopItem() {
        val item = loopItems.getOrNull(loopIndex) ?: return
        lastPlainTopic = item.topic
        currentTopic = item.topic
        val built = uk.pixelinteractor.app.scout.SearchQuery.build(item.topic, preference = loop.preference, news = loopNews)
        lastBuilt = built
        scoutPlain(built.query, googleOnly = true, suppressSpeak = loopBatch)
    }

    private fun handlePlaylist(text: String): Boolean {
        val value = text.trim()
        val lower = value.lowercase()
        Regex("""(?i)^(?:create a new playlist called|create playlist)\s+(.+)$""").find(value)?.let {
            val name = uk.pixelinteractor.app.scout.PlaylistName.clean(it.groupValues[1])
            val (playlist, created) = playlists.create(name)
            speak(if (created) "Created ${playlist.name}." else "${playlist.name} already exists.")
            return true
        }
        Regex("""(?i)^(?:add this to|put this in|add this to the)\s+(.+)$""").find(value)?.let {
            return addCurrentTo(uk.pixelinteractor.app.scout.PlaylistName.clean(it.groupValues[1]))
        }
        Regex("""(?i)^add to\s+(.+)$""").find(value)?.let {
            return addCurrentTo(uk.pixelinteractor.app.scout.PlaylistName.clean(it.groupValues[1]))
        }
        Regex("""(?i)^add\s+(\S+)\s+to\s+(.+)$""").find(value)?.let {
            val number = uk.pixelinteractor.app.scout.PlaylistName.number(it.groupValues[1]) ?: return@let
            val name = uk.pixelinteractor.app.scout.PlaylistName.clean(it.groupValues[2])
            val hit = youtubeHits.getOrNull(number - 1)
            if (hit == null) speak("There is no YouTube result $number.")
            else {
                playlists.add(name, uk.pixelinteractor.app.research.PlaylistStore.Item(hit.title, hit.watchUrl(), hit.id))
                speak("Added ${hit.title} to $name.")
            }
            return true
        }
        if (lower == "list my playlists") {
            speak(playlists.listSpoken())
            return true
        }
        Regex("""(?i)^(?:play|open)\s+(.+)$""").find(value)?.let {
            if (!lower.contains("playlist") && !it.groupValues[1].lowercase().startsWith("my ")) return@let
            return playNamedPlaylist(uk.pixelinteractor.app.scout.PlaylistName.clean(it.groupValues[1]))
        }
        Regex("""(?i)^play playlist\s+(.+)$""").find(value)?.let {
            return playNamedPlaylist(uk.pixelinteractor.app.scout.PlaylistName.clean(it.groupValues[1]))
        }
        Regex("""(?i)^remove this from\s+(.+)$""").find(value)?.let {
            val name = uk.pixelinteractor.app.scout.PlaylistName.clean(it.groupValues[1])
            val url = watchUrl(lastYoutubeUrl)
            speak(if (playlists.remove(name, url)) "Removed from $name." else "That item is not in $name.")
            return true
        }
        Regex("""(?i)^what(?:'s|s) in\s+(.+)$""").find(value)?.let {
            speak(playlists.spokenItems(uk.pixelinteractor.app.scout.PlaylistName.clean(it.groupValues[1])))
            return true
        }
        return false
    }

    private fun addCurrentTo(name: String): Boolean {
        if (lastYoutubeUrl.isBlank()) {
            speak("Nothing is selected to add.")
            return true
        }
        val item = uk.pixelinteractor.app.research.PlaylistStore.Item(lastYoutubeTitle.ifBlank { "Track" }, watchUrl(lastYoutubeUrl), lastYoutubeId)
        val (playlist, created) = playlists.add(name.ifBlank { "Watson" }, item)
        speak(if (created) "Created ${playlist.name} and added ${item.title}." else "Added ${item.title} to ${playlist.name}.")
        return true
    }

    private fun playNamedPlaylist(name: String): Boolean {
        val playlist = playlists.find(name)
        if (playlist == null || playlist.items.isEmpty()) {
            speak("I could not find a playlist called $name.")
            return true
        }
        playlistQueue = playlist.items
        playlistAt = 0
        openMedia(watchUrl(playlist.items.first().url), playlist.items.first().title)
        return true
    }

    private fun findYoutube(query: String) {
        speak("Finding $query on YouTube.")
        background {
            val hits = try {
                uk.pixelinteractor.app.research.YoutubeSearch.search(query).take(5)
            } catch (_: Exception) {
                emptyList()
            }
            main.post {
                youtubeHits = hits
                if (hits.isEmpty()) speak("No YouTube results came back.")
                else {
                    listMode = "youtube"
                    speak(hits.mapIndexed { i, hit -> "${i + 1}. ${hit.title}" }.joinToString(". ") + ". Say a number to play one.")
                }
            }
        }
    }

    private fun watchUrl(raw: String): String {
        return watsonLoop.watchUrl(raw)
    }

    private fun playYoutube(query: String) {
        speak("Searching YouTube for $query.")
        background {
            val hits = try {
                uk.pixelinteractor.app.research.YoutubeSearch.search(query)
            } catch (_: Exception) {
                emptyList()
            }
            main.post {
                val hit = hits.firstOrNull()
                if (hit == null) speak("No YouTube results came back.")
                else openMedia("https://m.youtube.com/watch?v=${hit.id}", hit.title)
            }
        }
    }

    private fun openMedia(url: String, title: String) {
        lastYoutubeUrl = watchUrl(url)
        lastYoutubeTitle = title
        lastYoutubeId = uk.pixelinteractor.app.youtube.YouTubeLinks.videoUrl(lastYoutubeUrl)?.substringAfter("v=").orEmpty()
        mediaPlaying = true
        ignoreSearchPages = false
        driver.holdSearchPages(false)
        speak("Playing $title.")
        driver.open(url)
        main.postDelayed({ driver.eval(PageScripts.media("play")) { } }, 1500)
    }

    private fun isAppCommand(kind: TalkCommands.Kind): Boolean {
        return kind in setOf(
            TalkCommands.Kind.STOP,
            TalkCommands.Kind.HELP,
            TalkCommands.Kind.MORE_RESULTS,
            TalkCommands.Kind.SCOUT_TROUBLE,
            TalkCommands.Kind.BACK,
            TalkCommands.Kind.FORWARD,
            TalkCommands.Kind.RELOAD,
            TalkCommands.Kind.NEXT,
            TalkCommands.Kind.PREVIOUS,
            TalkCommands.Kind.AGAIN,
            TalkCommands.Kind.HEADINGS,
            TalkCommands.Kind.JUMP_HEADING,
            TalkCommands.Kind.LINKS,
            TalkCommands.Kind.MORE_LINKS,
            TalkCommands.Kind.VOLUME_UP,
            TalkCommands.Kind.VOLUME_DOWN,
            TalkCommands.Kind.SET_VOLUME,
            TalkCommands.Kind.MUTE,
            TalkCommands.Kind.SAVE_THIS,
            TalkCommands.Kind.SAVE_PAGE,
            TalkCommands.Kind.READ_NOTES,
            TalkCommands.Kind.DELETE_NOTE,
            TalkCommands.Kind.GO_TO
        )
    }

    private fun dispatchCommand(command: TalkCommands.Command, text: String) {
        when (command.kind) {
            TalkCommands.Kind.STOP -> {
                interruptReading()
            }
            TalkCommands.Kind.HELP -> speak(helpText())
            TalkCommands.Kind.MORE_RESULTS -> moreResults()
            TalkCommands.Kind.NEW_SEARCH -> {
                if (command.argument.isNotBlank()) scout(command.argument)
                else {
                    expectedUntil = System.currentTimeMillis() + 20000
                    speak("Go ahead.")
                }
            }
            TalkCommands.Kind.SCOUT_TROUBLE -> speak(
                if (lastScoutQuery.isBlank()) "No scout search is open. Say search Google, search Mojeek, search OpenAlex, search Brave, search Bing, or search DuckDuckGo."
                else "The last scout query was $lastScoutQuery on $lastScoutEngine. Say search Google, search Mojeek, search OpenAlex, search Brave, search Bing, or search DuckDuckGo."
            )
            TalkCommands.Kind.GO_TO -> goTo(command.argument)
            TalkCommands.Kind.WEB_SEARCH -> research(command.argument, webOnly = true)
            TalkCommands.Kind.BACK -> {
                ignoreSearchPages = false
                if (driver.back()) speak("Going back.") else speak("There is no previous page.")
            }
            TalkCommands.Kind.FORWARD -> {
                ignoreSearchPages = false
                if (driver.forward()) speak("Going forward.") else speak("There is no next page.")
            }
            TalkCommands.Kind.RELOAD -> {
                ignoreSearchPages = false
                if (!needPage()) return
                lastSpokenUrl = ""
                driver.reload()
                speak("Reloading.")
            }
            TalkCommands.Kind.NEXT -> withPage { readSection(1) }
            TalkCommands.Kind.PREVIOUS -> withPage { readChunk(-1) }
            TalkCommands.Kind.AGAIN -> speak(lastChunk.ifBlank { "Nothing has been read yet." })
            TalkCommands.Kind.HEADINGS -> withPage { speakHeadings() }
            TalkCommands.Kind.JUMP_HEADING -> withPage { jumpHeading(command.number) }
            TalkCommands.Kind.LINKS -> withPage { speakLinks(reset = true) }
            TalkCommands.Kind.MORE_LINKS -> withPage { speakLinks(reset = false) }
            TalkCommands.Kind.CLICK -> withPage { click(command.argument) }
            TalkCommands.Kind.FORM -> withPage { speakForm() }
            TalkCommands.Kind.TYPE -> withPage { type(command.argument, "") }
            TalkCommands.Kind.TYPE_INTO -> withPage { type(command.argument, command.target) }
            TalkCommands.Kind.CHOOSE -> withPage { choose(command.argument, "") }
            TalkCommands.Kind.SELECT_FROM -> withPage { choose(command.argument, command.target) }
            TalkCommands.Kind.TICK -> withPage { tick(command.argument, true) }
            TalkCommands.Kind.UNTICK -> withPage { tick(command.argument, false) }
            TalkCommands.Kind.CLEAR -> withPage {
                lastClear = true
                type("", command.argument)
            }
            TalkCommands.Kind.PAGE_SEARCH -> withPage { pageSearch(command.argument) }
            TalkCommands.Kind.SUBMIT -> withPage { submit() }
            TalkCommands.Kind.SET_SLIDER -> withPage { slider(command.argument, command.number, 0) }
            TalkCommands.Kind.INCREASE -> withPage { slider(command.argument, null, 1) }
            TalkCommands.Kind.DECREASE -> withPage { slider(command.argument, null, -1) }
            TalkCommands.Kind.PAGE_VOLUME_UP -> withPage { media("up") }
            TalkCommands.Kind.PAGE_VOLUME_DOWN -> withPage { media("down") }
            TalkCommands.Kind.PAGE_VOLUME_SET -> withPage { media("set:${command.number}") }
            TalkCommands.Kind.PLAY -> withPage { media("play") }
            TalkCommands.Kind.PAUSE -> withPage { media("pause") }
            TalkCommands.Kind.VOLUME_UP -> speak(changeVolume(1, null, false))
            TalkCommands.Kind.VOLUME_DOWN -> speak(changeVolume(-1, null, false))
            TalkCommands.Kind.SET_VOLUME -> speak(changeVolume(0, command.number, command.percent))
            TalkCommands.Kind.MUTE -> mute()
            TalkCommands.Kind.SAVE_THIS -> savePassage()
            TalkCommands.Kind.SAVE_PAGE -> savePage()
            TalkCommands.Kind.REMEMBER -> remember(command.argument)
            TalkCommands.Kind.READ_NOTES -> speak(notes.readAloud())
            TalkCommands.Kind.DELETE_NOTE -> speak(if (notes.deleteLast()) "Deleted the last note." else "There is no note to delete.")
            TalkCommands.Kind.PICK -> pick(command.number)
            TalkCommands.Kind.RESEARCH -> scout(command.argument.ifBlank { text })
            TalkCommands.Kind.MORE_RESULTS, TalkCommands.Kind.NEW_SEARCH, TalkCommands.Kind.SCOUT_TROUBLE -> {}
        }
    }

    fun expectReply() {
        expectedUntil = System.currentTimeMillis() + 20000
    }

    private fun holdRoute(route: uk.pixelinteractor.app.scout.ScoutRouter.Route) {
        if (route.engine != null) armedEngine = route.engine
        if (route.include.isNotEmpty()) heldInclude = (heldInclude + route.include).distinct()
        if (route.exclude.isNotEmpty()) heldExclude = (heldExclude + route.exclude).distinct()
        if (route.dates.present()) heldDates = route.dates
        if (route.context.isNotBlank()) {
            heldContext = route.context
            heldContextKeywords = route.contextKeywords
            uk.pixelinteractor.app.scout.ScoutGate.rememberContext(route.context)
        }
        expectedUntil = System.currentTimeMillis() + 20000
        val engine = route.engine
        val extra = route.include.isNotEmpty() || route.exclude.isNotEmpty() || route.dates.present() || route.context.isNotBlank()
        speak(
            when {
                engine != null && extra -> "Next search will use $engine. I'll add that to the next search."
                engine != null -> "Next search will use $engine."
                else -> "I'll add that to the next search."
            }
        )
    }

    private fun scoutPlain(topic: String, googleOnly: Boolean, engine: String? = null, suppressSpeak: Boolean = false) {
        suppressScoutSpeak = suppressSpeak
        scout(topic, engine)
    }

    private fun scout(raw: String, forcedEngine: String? = null) {
        if (lastBuilt != null && raw == lastBuilt!!.query) {
            val built = lastBuilt!!
            lastScoutQuery = built.query
            scoutPlainQuery = built.query
            scoutBaseQuery = built.query
            scoutWebQuery = built.query
            scoutSubject = ""
            scoutSites = emptyList()
            scoutFilters = CurationEngine.Filters(built.query)
            scoutChain = uk.pixelinteractor.app.scout.ScoutEngines.defaultOrder
            scoutChainIndex = 0
            scoutSearchId += 1
            scoutAnnounced = false
            scoutRunning = true
            ignoreSearchPages = true
            driver.holdSearchPages(true)
            suppressScoutSpeak = false
            onBusy(true)
            runScoutEngine(scoutSearchId)
            return
        }
        val route = uk.pixelinteractor.app.scout.ScoutRouter.parse(raw)
        val include = (heldInclude + route.include).distinct()
        val exclude = (heldExclude + route.exclude).distinct()
        val dates = if (route.dates.present()) route.dates else heldDates
        val contextKeywords = route.contextKeywords.ifBlank { heldContextKeywords }
        if (route.context.isNotBlank()) uk.pixelinteractor.app.scout.ScoutGate.rememberContext(route.context)
        else if (heldContext.isNotBlank()) uk.pixelinteractor.app.scout.ScoutGate.rememberContext(heldContext)
        val chosen = forcedEngine ?: route.engine ?: armedEngine
        armedEngine = null
        heldInclude = emptyList()
        heldExclude = emptyList()
        heldDates = uk.pixelinteractor.app.scout.ScoutRouter.Dates()
        heldContext = ""
        heldContextKeywords = ""
        val built = uk.pixelinteractor.app.scout.ScoutGate.buildQuery(raw)
        var query = uk.pixelinteractor.app.scout.ScoutRouter.assembleQuery(
            built.keywords.ifBlank { if (uk.pixelinteractor.app.scout.ScoutRouter.topicRemains(route.core)) route.core else "" },
            (built.quotes + route.quotes).distinct(),
            include,
            contextKeywords.ifBlank { built.contextKeywords }
        )
        if (query.isBlank()) query = built.keywords.ifBlank { raw }
        query = SearchFix.cleanQuery(query).ifBlank { query }
        if (built.group == "evaluate") query = uk.pixelinteractor.app.scout.ScoutSearch.evaluateQuery(query)
        val spoken = uk.pixelinteractor.app.scout.ScoutRouter.spokenTopic(
            built.keywords,
            (built.quotes + route.quotes).distinct()
        ).ifBlank { built.keywords.ifBlank { query } }
        val usable = CurationEngine.Filters(query, include, exclude)
        lastScoutQuery = query
        scoutPlainQuery = query
        scoutBaseQuery = query
        scoutSubject = built.subject
        scoutDates = dates
        scoutExclude = exclude
        scoutSites = emptyList()
        scoutSiteIndex = 0
        scoutSiteHits = mutableListOf()
        pendingSiteSerp = false
        scoutWebQuery = uk.pixelinteractor.app.scout.ScoutRouter.webEngineQuery(
            query, exclude, dates, chosen ?: "Google", ""
        )
        scoutFilters = usable
        scoutCompare = built.group == "compare"
        scoutChain = if (chosen != null && chosen != "Google") listOf(chosen) + uk.pixelinteractor.app.scout.ScoutEngines.defaultOrder.filter { it != chosen }
        else uk.pixelinteractor.app.scout.ScoutEngines.defaultOrder
        scoutChainIndex = 0
        scoutSearchId += 1
        scoutAnnounced = false
        scoutRunning = true
        ignoreSearchPages = true
        driver.holdSearchPages(true)
        val startingEngine = scoutChain.first()
        val chosenNonDefault = chosen != null && chosen != "Google"
        if (!suppressScoutSpeak) speak(uk.pixelinteractor.app.scout.ScoutRouter.startSpeech(startingEngine, spoken, chosenNonDefault))
        suppressScoutSpeak = false
        onBusy(true)
        runScoutEngine(scoutSearchId)
    }

    private fun runScoutEngine(searchId: Int) {
        if (searchId != scoutSearchId) return
        if (scoutChainIndex >= scoutChain.size) {
            if (shortRetry && lastRestrictive && lastBuilt != null) {
                shortRetry = false
                lastRestrictive = false
                val retry = uk.pixelinteractor.app.scout.SearchQuery.withoutRestrictive(lastBuilt!!)
                lastBuilt = retry
                scoutRunning = true
                speak("No results with that restriction. Trying again without it.")
                scoutPlain(retry.query, googleOnly = true)
                return
            }
            scoutRunning = false
            pendingLeadQuery = ""
            onBusy(false)
            if (loopBatch && loopIndex + 1 < loopItems.size) {
                loopIndex += 1
                startLoopItem()
                return
            }
            if (loopBatch && loopGroups.isNotEmpty()) {
                presentCuratorGroups()
                return
            }
            loopItems = emptyList()
            loopBatch = false
            pendingLeadQuery = ""
            speak("All engines failed. The last search page showed: ${driver.lastSerpShown.ifBlank { "no result titles" }}.")
            return
        }
        val engine = scoutChain[scoutChainIndex]
        if (engine == "OpenAlex") {
            background {
                val rawHits = try {
                    uk.pixelinteractor.app.scout.ScoutSearch.openAlexRaw(
                        scoutPlainQuery, openAlexKey(), scoutCompare, scoutDates
                    )
                } catch (e: Exception) {
                    logScoutFailure(engine, "error")
                    emptyList()
                }
                main.post {
                    if (searchId != scoutSearchId) return@post
                    if (uk.pixelinteractor.app.scout.ScoutEngines.shouldFallback(rawHits.size, false)) {
                        logScoutFailure(engine, "empty")
                        scoutChainIndex += 1
                        runScoutEngine(searchId)
                    } else {
                        val ranked = uk.pixelinteractor.app.scout.ScoutSearch.rankAndFilter(rawHits, scoutPlainQuery, scoutFilters, rules, dedupeByUrl = true)
                        if (ranked.isEmpty()) {
                            scoutRunning = false
                            onBusy(false)
                            speak("The filters removed every result.")
                        } else presentScout(ranked, engine)
                    }
                }
            }
            return
        }
        scoutWebQuery = uk.pixelinteractor.app.scout.ScoutRouter.webEngineQuery(
            scoutBaseQuery, scoutExclude, scoutDates, engine, ""
        )
        pendingSerpQuery = scoutWebQuery
        pendingScoutSerp = true
        pendingFilters = scoutFilters
        serpConsentClicks = 0
        serpGeneration += 1
        val url = if (loopNews && engine == "Google") ResearchSearch.googleNewsUrl(scoutWebQuery) else engineUrl(engine, scoutWebQuery)
        driver.open(url)
        armSerpTimeout(serpGeneration, if (engine == "Google") 15000 else 10000)
    }

    private fun engineUrl(engine: String, query: String): String = when (engine) {
        "Brave" -> ResearchSearch.braveUrl(query)
        "Mojeek" -> ResearchSearch.mojeekUrl(query)
        "Bing" -> ResearchSearch.bingUrl(query)
        "DuckDuckGo" -> ResearchSearch.duckUrl(query)
        else -> ResearchSearch.googleUrl(query)
    }

    private fun presentScout(hits: List<ResearchSearch.Hit>, engine: String) {
        pendingSerpQuery = ""
        pendingScoutSerp = false
        pendingMainHits = hits
        pendingMainEngine = engine
        if (scoutSites.isNotEmpty()) {
            scoutSiteIndex = 0
            scoutSiteHits = mutableListOf()
            runSiteSearch(scoutSearchId)
            return
        }
        finishScoutPresent(hits, engine)
    }

    private fun finishScoutPresent(hits: List<ResearchSearch.Hit>, engine: String) {
        val ranked = rankLeadHits(uk.pixelinteractor.app.scout.PortalGroups.rank(hits, scoutPlainQuery, loopNews))
        if (loopItems.size > 1) {
            loopGroups += (loopItems.getOrNull(loopIndex)?.topic ?: scoutPlainQuery) to ranked
            loopIndex += 1
            if (loopIndex < loopItems.size) {
                startLoopItem()
                return
            }
            presentCuratorGroups()
            return
        }
        scoutRunning = false
        ignoreSearchPages = true
        pendingSiteSerp = false
        onBusy(false)
        pendingSerpQuery = ""
        pendingScoutSerp = false
        lastScoutEngine = engine
        scoutHits = ranked
        scoutOffset = 0
        scoutAnnounced = true
        if (lengthyOn) {
            lengthyTopic = currentTopic.ifBlank { lastPlainTopic }
            ranked.map { hostOf(it.url) }.filter { it.isNotBlank() }.forEach { host ->
                if (host !in lengthySeenSites) lengthySeenSites += host
            }
            lengthyWords = ranked.flatMap { uk.pixelinteractor.app.scout.SearchQuery.meaningful(it.title + " " + it.snippet) }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(6).toMutableList()
        }
        rememberResearchPlace()
        showScoutPage()
    }

    private fun presentCuratorGroups() {
        val merged = mutableListOf<ResearchSearch.Hit>()
        loopGroups.forEach { merged += it.second.take(3) }
        loopItems = emptyList()
        loopBatch = false
        scoutRunning = false
        ignoreSearchPages = true
        pendingSiteSerp = false
        onBusy(false)
        lastScoutEngine = "Google"
        scoutHits = merged
        scoutOffset = 0
        scoutAnnounced = true
        rememberResearchPlace()
        showGroupedPage()
    }

    private fun showGroupedPage() {
        listMode = "results"
        var number = 1
        val spoken = loopGroups.joinToString(" ") { (topic, hits) ->
            val slice = hits.take(3)
            val line = slice.joinToString(". ") { hit ->
                val bit = "$number. ${hit.title}, ${hit.source}"
                number += 1
                bit
            }
            "$topic. $line"
        }
        speak("From $lastScoutEngine. $spoken Say a number to open it.")
    }

    private fun runSiteSearch(searchId: Int) {
        if (searchId != scoutSearchId) return
        if (scoutSiteIndex >= scoutSites.size) {
            val merged = uk.pixelinteractor.app.scout.ScoutSites.interleave(pendingMainHits, scoutSiteHits)
            finishScoutPresent(merged.ifEmpty { pendingMainHits }, pendingMainEngine)
            return
        }
        val site = scoutSites[scoutSiteIndex]
        val engine = if (pendingMainEngine == "OpenAlex") "Google" else pendingMainEngine.ifBlank { "Google" }
        scoutSiteEngine = engine
        val query = uk.pixelinteractor.app.scout.ScoutSites.siteQuery(site.domain, scoutPlainQuery)
        pendingSiteSerp = true
        pendingScoutSerp = true
        pendingSerpQuery = query
        serpConsentClicks = 0
        serpGeneration += 1
        driver.open(engineUrl(engine, query))
        armSiteTimeout(serpGeneration, searchId)
    }

    private fun armSiteTimeout(generation: Int, searchId: Int) {
        main.postDelayed({
            if (generation == serpGeneration && pendingSiteSerp && searchId == scoutSearchId) {
                logScoutFailure("site", "timeout")
                pendingSerpQuery = ""
                pendingSiteSerp = false
                scoutSiteIndex += 1
                runSiteSearch(searchId)
            }
        }, 6000)
    }

    private fun advanceSiteSearch() {
        pendingSerpQuery = ""
        pendingSiteSerp = false
        scoutSiteIndex += 1
        runSiteSearch(scoutSearchId)
    }

    private fun logScoutFailure(engine: String, reason: String) {
        val line = "$engine $reason ${System.currentTimeMillis()}"
        scoutFailures += line
        while (scoutFailures.size > 20) scoutFailures.removeAt(0)
        android.util.Log.i("WatsonScout", line)
    }

    private fun showScoutPage() {
        val slice = scoutHits.drop(scoutOffset).take(5)
        if (slice.isEmpty()) {
            speak("That is the end of the results.")
            return
        }
        results = slice
        listMode = "results"
        val spoken = slice.mapIndexed { i, hit -> "${scoutOffset + i + 1}. ${hit.title}, ${hit.source}" }.joinToString(". ")
        scoutOffset += slice.size
        val more = if (scoutOffset < scoutHits.size) " Say more results to hear more." else ""
        val prefix = if (scoutAnnounced && scoutOffset == slice.size) "From $lastScoutEngine. " else ""
        speak(prefix + spoken + " Say a number to open it." + more)
    }

    private fun moreResults() {
        if (scoutHits.isEmpty()) {
            speak("There are no more results.")
            return
        }
        showScoutPage()
    }

    private fun needPage(): Boolean {
        if (driver.pageOpen) return true
        speak("No page is open.")
        return false
    }

    private fun withPage(block: () -> Unit) {
        if (!needPage()) return
        driver.refresh {
            links = it?.links ?: links
            headings = it?.headings ?: headings
            pageText = it?.text ?: pageText
            pageTitle = it?.title ?: pageTitle
            pageUrl = it?.url ?: pageUrl
            block()
        }
    }

    private fun goTo(target: String) {
        val cleaned = TalkCommands.cleanGoTarget(target)
        if (TalkCommands.looksLikeDomain(cleaned)) {
            ignoreSearchPages = false
            driver.holdSearchPages(false)
            speak("Opening ${TalkCommands.spokenAddress(cleaned)}.")
            driver.open(TalkCommands.domainUrl(cleaned))
            return
        }
        NamedSites.match("go to $cleaned")?.let {
            ignoreSearchPages = false
            driver.holdSearchPages(false)
            speak("Opening ${it.name}.")
            driver.open(it.url)
            return
        }
        ignoreSearchPages = false
        driver.holdSearchPages(false)
        if (driver.pageOpen) {
            driver.refresh { snap ->
                links = snap?.links ?: links
                val match = strongLink(cleaned)
                if (match != null) clickLink(match) else openSearch(cleaned)
            }
            return
        }
        openSearch(cleaned)
    }

    private fun strongLink(target: String): PageDriver.Link? {
        val spoken = target.trim()
        links.firstOrNull { it.title.equals(spoken, true) }?.let { return it }
        val words = spoken.lowercase().split(Regex("\\s+")).filter { it.length > 2 }
        return links.firstOrNull { link ->
            val host = hostOf(link.url)
            words.isNotEmpty() && words.all { host.contains(it) }
        }
    }

    private fun openSearch(target: String) {
        speak("Looking up $target.")
        background {
            try {
                val web = ResearchSearch.search(target, CurationEngine.Filters(target), rules, webOnly = true).first
                main.post {
                    val preferred = preferHost(web, target) ?: web.firstOrNull()
                    if (preferred != null) {
                        speak("Opening ${preferred.title}.")
                        driver.open(preferred.url)
                    } else {
                        startSerp(target, CurationEngine.Filters(target), webOnly = true, goTo = true)
                    }
                }
            } catch (e: Exception) {
                main.post { speak("I could not look up $target. ${e.message ?: "The search failed."}") }
            }
        }
    }

    private fun preferHost(hits: List<ResearchSearch.Hit>, target: String): ResearchSearch.Hit? {
        val words = target.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 2 }
        if (words.isEmpty()) return null
        return hits.firstOrNull { hit ->
            val host = hostOf(hit.url)
            words.any { host.contains(it) }
        }
    }

    private fun research(raw: String, webOnly: Boolean) {
        val filters = CurationEngine.parse(raw)
        if (filters.parseError.isNotBlank()) {
            speak(filters.parseError)
            return
        }
        val query = RequestCleaner.topicFrom(filters.query.ifBlank { raw }).ifBlank { filters.query.ifBlank { raw } }
        speak(if (webOnly) "Searching the web for $query." else "Searching for $query.")
        background {
            try {
                val (hits, report) = ResearchSearch.search(query, filters, rules, webOnly)
                val webMissing = hits.none { it.source == "web" }
                main.post {
                    if (hits.isEmpty() && (filters.mustInclude.isNotEmpty() || filters.mustExclude.isNotEmpty()) && report.contains("None of the results passed")) {
                        speak(report.ifBlank { "The filters removed every result." })
                        return@post
                    }
                    if (webMissing) {
                        results = hits
                        startSerp(query, filters, webOnly, goTo = false)
                        return@post
                    }
                    if (hits.isEmpty()) {
                        speak("I searched for $query and found no results.")
                        return@post
                    }
                    showResults(hits, report)
                }
            } catch (e: Exception) {
                main.post { speak("The search for $query failed. ${e.message ?: "No details."}") }
            }
        }
    }

    private fun showResults(hits: List<ResearchSearch.Hit>, report: String) {
        scoutHits = emptyList()
        scoutOffset = 0
        results = hits.take(5)
        listMode = "results"
        speak(spokenResults(results) + " Say a number to open it. $report".trim())
    }

    private fun startSerp(query: String, filters: CurationEngine.Filters, webOnly: Boolean, goTo: Boolean, scout: Boolean = false) {
        pendingSerpQuery = ResearchSearch.engineQuery(query, filters)
        pendingSerpWebOnly = webOnly
        pendingGoTo = goTo
        pendingScoutSerp = scout
        pendingFilters = filters
        serpStage = 0
        serpConsentClicks = 0
        serpGeneration += 1
        onBusy(true)
        driver.open(ResearchSearch.googleUrl(pendingSerpQuery))
        armSerpTimeout(serpGeneration)
        armSerpBound(serpGeneration)
    }

    private fun armSerpTimeout(generation: Int, timeoutMs: Long = 10000) {
        main.postDelayed({
            if (generation == serpGeneration && pendingSerpQuery.isNotBlank()) {
                advanceSerp("timeout")
            }
        }, timeoutMs)
    }

    private fun cancelSerp() {
        pendingSerpQuery = ""
        pendingGoTo = false
        pendingScoutSerp = false
        pendingSiteSerp = false
        scoutSites = emptyList()
        scoutChain = emptyList()
        scoutSearchId += 1
        scoutRunning = false
        serpGeneration += 1
        onBusy(false)
    }

    private fun isSearchEngineHost(url: String): Boolean {
        val host = hostOf(url)
        return host.contains("google.") || host.contains("brave.") || host.contains("mojeek.") ||
            host.contains("bing.") || host.contains("duckduckgo.")
    }

    private fun handleSerpPage(generation: Int) {
        if (generation != serpGeneration || pendingSerpQuery.isBlank()) return
        val query = pendingSerpQuery
        driver.extractSerp { consent, hits ->
            if (generation != serpGeneration || pendingSerpQuery.isBlank()) return@extractSerp
            if (consent) {
                serpConsentClicks += 1
                if (serpConsentClicks <= 1) {
                    main.postDelayed({ handleSerpPage(generation) }, 900)
                } else {
                    advanceSerp("consent")
                }
                return@extractSerp
            }
            val engine = scoutChain.getOrNull(scoutChainIndex) ?: "Google"
            val kept = hits.filter { SerpLinks.keep(it.first, it.second) }
            val cleanHits = if (engine == "Mojeek") MojeekFilter.filter(kept) else kept
            if (cleanHits.isEmpty()) {
                val diagnosis = SearchFix.diagnose(driver.lastSerpShown, query, driver.lastSearchBox)
                if (diagnosis.kind == "captcha") {
                    speak(diagnosis.spoken + " I will leave it for you. Say use Mojeek if you want another engine.")
                    extra.blockedUrl = pageUrl
                    logScoutFailure(engine, "captcha")
                    return@extractSerp
                }
                if (diagnosis.kind == "consent" && serpConsentClicks < 1) {
                    serpConsentClicks += 1
                    driver.eval(WebBlockers.clearScript("accept")) {
                        main.postDelayed({
                            driver.extractSerp { stillConsent, _ ->
                                if (stillConsent || driver.lastConsent) {
                                    speak("The consent banner is still there.")
                                    advanceSerp("consent")
                                } else {
                                    speak("I got through the consent banner.")
                                    pendingSerpQuery = query
                                    driver.open(engineUrl(engine, query))
                                }
                            }
                        }, 700)
                    }
                    return@extractSerp
                }
                if (!serpRetried && diagnosis.retryQuery.isNotBlank()) {
                    serpRetried = true
                    speak(diagnosis.spoken)
                    main.postDelayed({
                        pendingSerpQuery = diagnosis.retryQuery
                        driver.open(engineUrl(engine, diagnosis.retryQuery))
                    }, 800)
                    return@extractSerp
                }
                if (!serpRetried) {
                    serpRetried = true
                    val cleaned = SearchFix.cleanQuery(query)
                    main.postDelayed({
                        pendingSerpQuery = cleaned.ifBlank { query }
                        driver.open(engineUrl(engine, cleaned.ifBlank { query }))
                    }, 800)
                    return@extractSerp
                }
                if (pendingSiteSerp) {
                    logScoutFailure("site", "empty")
                    advanceSiteSearch()
                    return@extractSerp
                }
                logScoutFailure(engine, "empty")
                advanceSerp("empty")
                return@extractSerp
            }
            serpRetried = false
            finishSerp(cleanHits, query)
        }
    }

    private fun advanceSerp(reason: String) {
        if (pendingSerpQuery.isBlank()) return
        if (pendingSiteSerp) {
            logScoutFailure("site", reason)
            advanceSiteSearch()
            return
        }
        if (pendingScoutSerp) {
            logScoutFailure(scoutChain.getOrNull(scoutChainIndex) ?: "search", reason)
            pendingSerpQuery = ""
            scoutChainIndex += 1
            runScoutEngine(scoutSearchId)
            return
        }
        if (serpStage >= 4) {
            val leftover = results
            val query = pendingSerpQuery
            val goTo = pendingGoTo
            pendingSerpQuery = ""
            pendingGoTo = false
            onBusy(false)
            if (goTo) {
                speak("The site could not be found.")
            } else if (leftover.isNotEmpty()) {
                results = leftover.take(5)
                listMode = "results"
                speak(spokenResults(results) + " Say a number to open it.")
            } else {
                pendingLeadQuery = ""
                speak("No results came back for $query.")
            }
            return
        }
        serpStage += 1
        serpConsentClicks = 0
        serpGeneration += 1
        val query = pendingSerpQuery
        val next = when (serpStage) {
            1 -> ResearchSearch.braveUrl(query)
            2 -> ResearchSearch.mojeekUrl(query)
            3 -> ResearchSearch.bingUrl(query)
            else -> ResearchSearch.duckUrl(query)
        }
        driver.open(next)
        armSerpTimeout(serpGeneration)
    }

    private fun finishSerp(hits: List<Pair<String, String>>, query: String) {
        pendingSerpQuery = ""
        val webHits = hits.map {
            ResearchSearch.Hit(it.first, it.second, "", uk.pixelinteractor.app.scout.ScoutSearch.hostOf(it.second).ifBlank { "web" })
        }
        val pool = if (pendingSerpWebOnly) webHits else webHits + results.filter { it.source != "web" }
        if (pendingSiteSerp) {
            scoutSiteHits += webHits.take(5)
            advanceSiteSearch()
            return
        }
        if (pendingScoutSerp) {
            val engine = scoutChain.getOrNull(scoutChainIndex) ?: "Google"
            val curated = uk.pixelinteractor.app.scout.ScoutSearch.rankAndFilter(webHits, scoutPlainQuery, pendingFilters, rules, dedupeByUrl = true)
            if (curated.isEmpty()) {
                if (pendingFilters.mustExclude.isNotEmpty()) {
                    scoutRunning = false
                    speak("The filters removed every result.")
                    onBusy(false)
                    pendingScoutSerp = false
                    return
                }
                presentScout(webHits.take(15), engine)
                return
            }
            presentScout(curated, engine)
            return
        }
        val (curated, report) = ResearchSearch.curateHits(pool, pendingFilters, rules, pendingSerpWebOnly)
        onBusy(false)
        if (curated.isEmpty()) {
            speak("The filters removed every result.")
            pendingGoTo = false
            return
        }
        if (pendingGoTo) {
            pendingGoTo = false
            val preferred = preferHost(curated, query) ?: curated.first()
            speak("Opening ${preferred.title}.")
            driver.open(preferred.url)
            return
        }
        showResults(curated, report)
    }

    private fun consumeExpected(): Boolean {
        val open = System.currentTimeMillis() < expectedUntil
        expectedUntil = 0
        return open
    }

    private fun spokenFallbackAllowed(text: String, expected: Boolean): Boolean {
        val lower = text.lowercase().trim()
        val explicit = listOf("check ", "clear ", "choose ", "select ", "type ")
        if (explicit.any { lower.startsWith(it) }) return true
        return uk.pixelinteractor.app.scout.ScoutGate.acceptsSpoken(text, expected)
    }

    private fun armSerpBound(generation: Int) {
        main.postDelayed({
            if (generation == serpGeneration && pendingSerpQuery.isNotBlank()) {
                pendingSerpQuery = ""
                pendingScoutSerp = false
                onBusy(false)
                speak("The search pages took too long.")
            }
        }, 70000)
    }

    private fun pick(number: Int) {
        val index = number - 1
        when (listMode) {
            "youtube" -> {
                val hit = youtubeHits.getOrNull(index)
                if (hit == null) speak("There is no YouTube result $number.")
                else openMedia(hit.watchUrl(), hit.title)
            }
            "results" -> {
                val hit = if (scoutHits.isNotEmpty()) scoutHits.getOrNull(index) else results.getOrNull(index)
                if (hit == null) speak("There is no result $number.")
                else {
                    ignoreSearchPages = false
                    driver.holdSearchPages(false)
                    speak("Opening ${hit.title}.")
                    driver.open(hit.url)
                }
            }
            "links" -> {
                val hit = links.getOrNull(index)
                if (hit == null) speak("There is no link $number.")
                else clickLink(hit)
            }
            "headings" -> jumpHeading(number)
            "choices", "boxes" -> {
                driver.eval(PageScripts.pickChoice(index)) { raw ->
                    val obj = json(raw)
                    when {
                        obj?.optBoolean("ok") == true && obj.has("value") && lastClear -> {
                            lastClear = false
                            speak("Cleared.")
                        }
                        obj?.optBoolean("ok") == true && obj.has("value") -> speak("${obj.optString("label").ifBlank { "Choice $number" }} is now ${obj.optString("value")}.")
                        obj?.optBoolean("ok") == true -> afterClick(raw, "choice $number")
                        else -> speak("There is no choice $number.")
                    }
                }
            }
            else -> speak("There is no numbered list open. Say links, or search for a topic.")
        }
    }

    private fun clickLink(hit: PageDriver.Link) {
        if (hit.url.startsWith("http")) {
            ignoreSearchPages = false
            driver.holdSearchPages(false)
            speak("Opening ${hit.title}.")
            driver.open(hit.url)
        } else {
            driver.eval(PageScripts.clickIndex(hit.index)) { raw ->
                afterClick(raw, hit.title)
            }
        }
    }

    private fun readChunk(direction: Int) {
        readSection(direction)
    }

    private fun sections(): List<String> {
        if (pageText.isBlank()) return emptyList()
        if (headings.isEmpty()) return pageText.chunked(900).map { it.trim() }.filter { it.isNotBlank() }
        val parts = mutableListOf<String>()
        var rest = pageText
        headings.forEach { heading ->
            val at = rest.indexOf(heading)
            if (at > 0) {
                parts += rest.substring(0, at).trim()
                rest = rest.substring(at)
            }
        }
        if (rest.isNotBlank()) parts += rest.trim()
        return parts.filter { it.isNotBlank() }.ifEmpty { listOf(pageText) }
    }

    private fun readSection(direction: Int) {
        if (pageText.isBlank()) {
            speak("No page is open to read.")
            return
        }
        val parts = sections()
        if (direction < 0) sectionIndex = (sectionIndex - 1).coerceAtLeast(0)
        if (sectionIndex >= parts.size) {
            speak("That is the end of the page.")
            keepReading = false
            readingDocument = false
            return
        }
        lastChunk = parts[sectionIndex]
        lastChunkStart = sectionIndex
        lastChunkEnd = sectionIndex + 1
        readingDocument = true
        speak(lastChunk)
        sectionIndex += 1
        readingPaused = false
        rememberResearchPlace()
    }

    fun onSpeechIdle() {
        if (keepReading && !readingPaused) readSection(1)
    }

    fun interruptReading() {
        keepReading = false
        readingPaused = true
        readingDocument = false
        stopSpeech()
        speak("Stopped.")
    }

    private fun rememberResearchPlace() {
        watsonLoop.rememberPlace(pageUrl, pageText, sectionIndex, listMode)
        watsonLoop.scoutHits = scoutHits
        watsonLoop.resultsOpen = listMode == "results"
        watsonLoop.pageUrl = pageUrl
        watsonLoop.pageText = pageText
        watsonLoop.lastChunk = lastChunk
        watsonLoop.currentTopic = currentTopic
    }

    private fun restoreResearch() {
        ignoreSearchPages = listMode == "results" || scoutHits.isNotEmpty()
        driver.holdSearchPages(ignoreSearchPages)
        if (watsonLoop.researchUrl.isNotBlank() && watsonLoop.researchListMode != "results") {
            pageUrl = watsonLoop.researchUrl
            pageText = watsonLoop.researchText.ifBlank { pageText }
            sectionIndex = watsonLoop.researchSection
            listMode = watsonLoop.researchListMode
            if (pageUrl.isNotBlank() && pageUrl != driver.last?.url) driver.open(pageUrl)
            speak(lastChunk.ifBlank { "Back to research." })
            return
        }
        if (scoutHits.isNotEmpty()) {
            listMode = "results"
            speak("Back to research.")
            showScoutPage()
            return
        }
        speak("Back to research.")
    }

    private fun syncLoop() {
        watsonLoop.resultsOpen = listMode == "results"
        watsonLoop.mediaPlaying = mediaPlaying
        watsonLoop.currentTopic = currentTopic
        watsonLoop.pageTitle = pageTitle
        watsonLoop.pageUrl = pageUrl
        watsonLoop.pageText = pageText
        watsonLoop.lastChunk = lastChunk
        watsonLoop.lastYoutubeTitle = lastYoutubeTitle
        watsonLoop.lastYoutubeUrl = lastYoutubeUrl
        watsonLoop.lastYoutubeId = lastYoutubeId
        watsonLoop.youtubeHits = youtubeHits.map { it.title to it.watchUrl() }
        watsonLoop.scoutHits = scoutHits
        watsonLoop.lastBuilt = lastBuilt
    }

    private fun handleDocuments(lower: String, text: String): Boolean {
        when (lower) {
            "pause reading" -> {
                keepReading = false
                readingPaused = true
                readingDocument = false
                stopSpeech()
                speak("Paused reading.")
                return true
            }
            "carry on" -> {
                if (!readingPaused && lastChunk.isBlank()) {
                    speak("Nothing is paused.")
                    return true
                }
                readingPaused = false
                readingDocument = true
                speak(lastChunk.ifBlank { "Carrying on." })
                return true
            }
            "keep reading", "read" -> {
                keepReading = lower == "keep reading"
                withPage { readSection(1) }
                return true
            }
            "join next pages" -> {
                joinNextPages()
                return true
            }
            "gather today's research", "gather todays research" -> {
                val file = dayResearch.gather(notes)
                speak(dayResearch.spokenSummary(file))
                return true
            }
            "share today's research", "share todays research" -> {
                val file = dayResearch.gather(notes)
                shareFile?.invoke(file) ?: speak("Sharing is not available.")
                speak(dayResearch.spokenSummary(file))
                return true
            }
        }
        return false
    }

    private fun handleLengthy(lower: String, text: String): Boolean {
        if (lower.startsWith("keep ")) {
            val number = uk.pixelinteractor.app.scout.PlaylistName.number(lower.removePrefix("keep ").trim())
                ?: return false
            val hit = scoutHits.getOrNull(number - 1)
            if (hit == null) speak("There is no result $number.")
            else {
                portfolio.appendText("${hit.title}\n${hit.url}\n${hit.snippet}\n\n")
                speak("Kept ${hit.title}.")
            }
            return true
        }
        when (lower) {
            "read my portfolio" -> {
                speak(if (portfolio.exists() && portfolio.readText().isNotBlank()) portfolio.readText() else "Your portfolio is empty.")
                return true
            }
            "next round" -> {
                if (lengthyTopic.isBlank() && lastPlainTopic.isBlank()) {
                    speak("There is no lengthy search to continue.")
                    return true
                }
                val topic = lengthyTopic.ifBlank { lastPlainTopic }
                val exclude = lengthySeenSites.take(3)
                val extra = lengthyWords.firstOrNull().orEmpty()
                val built = uk.pixelinteractor.app.scout.SearchQuery.build(
                    topic, preference = loop.preference, extraExcludeSites = exclude, extraWord = extra
                )
                lastBuilt = built
                speak("Searching for ${built.spoken}.")
                scoutPlain(built.query, googleOnly = true)
                return true
            }
            "read related words" -> {
                speak(if (lengthyWords.isEmpty()) "I have no related words yet." else lengthyWords.joinToString(", "))
                return true
            }
            "on this site" -> {
                val host = hostOf(pageUrl)
                if (host.isBlank()) speak("No page is open.")
                else {
                    val topic = lengthyTopic.ifBlank { lastPlainTopic }.ifBlank { currentTopic }
                    val built = uk.pixelinteractor.app.scout.SearchQuery.build("$topic on $host")
                    lastBuilt = built
                    speak("Searching for ${built.spoken}.")
                    scoutPlain(built.query, googleOnly = true)
                }
                return true
            }
            "i'm moving on", "im moving on", "leave lengthy mode", "finish lengthy" -> {
                lengthyOn = false
                speak("Leaving lengthy mode.")
                return true
            }
        }
        if (lower.startsWith("use ") && lengthyOn) {
            val word = text.removePrefix("use ").removePrefix("Use ").trim()
            if (word.isNotBlank() && lengthyWords.any { it.equals(word, true) }) {
                val built = uk.pixelinteractor.app.scout.SearchQuery.build(
                    lengthyTopic.ifBlank { lastPlainTopic }, extraWord = word
                )
                lastBuilt = built
                scoutPlain(built.query, googleOnly = true)
                return true
            }
        }
        return false
    }

    private fun joinNextPages() {
        if (pageUrl.isBlank()) {
            speak("No page is open.")
            return
        }
        val next = pageNextUrl.ifBlank {
            links.firstOrNull { it.title.equals("next", true) || it.title.contains("next page", true) }?.url.orEmpty()
        }
        if (next.isBlank() || !joinedUrls.add(next) || next == pageUrl) {
            speak("There is no further page to join.")
            return
        }
        joining = true
        joinBase = pageText
        speak("Joining the next page.")
        background {
            val fetched = try {
                uk.pixelinteractor.app.net.PageFetch.get(next).text
            } catch (_: Exception) {
                ""
            }
            main.post {
                if (fetched.isNotBlank()) {
                    pageText = (pageText + "\n\n" + fetched.replace(Regex("<[^>]+>"), " ")).replace(Regex("\\s+"), " ").trim()
                    joining = false
                    speak("Joined the next page. The document is ready to read.")
                } else {
                    driver.open(next)
                }
            }
        }
    }

    private fun maybeFetchGutenberg(url: String) {
        val match = Regex("""gutenberg\.org/(?:ebooks|files)/(\d+)""").find(url) ?: return
        val id = match.groupValues[1]
        background {
            val plain = listOf(
                "https://www.gutenberg.org/cache/epub/$id/pg$id.txt",
                "https://www.gutenberg.org/files/$id/$id-0.txt"
            ).firstNotNullOfOrNull { candidate ->
                val result = try {
                    uk.pixelinteractor.app.net.PageFetch.get(candidate)
                } catch (_: Exception) {
                    null
                }
                result?.takeIf { it.ok && it.text.length > 200 }?.text
            }
            if (!plain.isNullOrBlank()) {
                main.post {
                    pageText = plain
                    speak("Loaded the plain text edition.")
                }
            }
        }
    }

    private fun speakHeadings() {
        if (headings.isEmpty()) {
            speak("I found no headings on this page.")
            return
        }
        listMode = "headings"
        speak(headings.mapIndexed { i, h -> "${i + 1}. $h" }.joinToString(". ") + ". Say a number to jump.")
    }

    private fun jumpHeading(number: Int) {
        driver.eval(PageScripts.jumpHeading(number)) { raw ->
            val obj = json(raw)
            if (obj?.optBoolean("ok") == true) {
                val heading = obj.optString("text")
                val after = obj.optString("after")
                val spoken = ("$heading. $after").trim()
                lastChunk = spoken
                val at = pageText.indexOf(heading).takeIf { it >= 0 } ?: 0
                lastChunkStart = at
                lastChunkEnd = (at + spoken.length).coerceAtMost(pageText.length)
                speak("Heading $number. $spoken")
            } else speak("I could not find heading $number.")
        }
    }

    private fun speakLinks(reset: Boolean) {
        if (links.isEmpty()) {
            speak("I found no links on this page.")
            return
        }
        if (reset) linkOffset = 0
        val slice = links.drop(linkOffset).take(5)
        if (slice.isEmpty()) {
            speak("That is the end of the links.")
            return
        }
        listMode = "links"
        val spoken = slice.mapIndexed { i, link -> "${linkOffset + i + 1}. ${link.title}" }.joinToString(". ")
        linkOffset += slice.size
        speak("$spoken. Say a number to open it.")
    }

    private fun click(query: String) {
        driver.eval(PageScripts.click(query)) { raw -> afterClick(raw, query) }
    }

    private fun afterClick(raw: String, query: String) {
        val obj = json(raw)
        when {
            obj?.optBoolean("ok") == true -> {
                speak("Clicked ${obj.optString("label").ifBlank { query }}.")
                main.postDelayed({ driver.refresh { } }, 600)
            }
            obj?.optString("reason") == "ambiguous" -> offerChoices(obj)
            else -> speak("I tried to click $query and could not find it.")
        }
    }

    private fun offerChoices(obj: JSONObject) {
        val array = obj.optJSONArray("choices")
        val choices = if (array == null) emptyList() else (0 until array.length()).map { array.optString(it) }
        listMode = "choices"
        speak("That matches more than one: " + choices.mapIndexed { i, c -> "${i + 1}. $c" }.joinToString(". ") + ". Say a number.")
    }

    private fun speakForm() {
        driver.refresh { snap ->
            if (snap == null || snap.controls.isEmpty()) speak("I found no form controls on this page.")
            else speak(snap.controls.joinToString(". "))
        }
    }

    private fun type(value: String, field: String) {
        driver.eval(PageScripts.typeInto(value, field)) { raw ->
            val obj = json(raw)
            if (obj?.optString("reason") == "choose") {
                pendingType = value
                listMode = "boxes"
                speak("Which box? ${choices(obj)}. Say a number.")
            } else if (lastClear && obj?.optBoolean("ok") == true) {
                lastClear = false
                speak("Cleared.")
            } else speakTyped(raw, field.ifBlank { "the box" })
        }
    }

    private fun speakTyped(raw: String, field: String) {
        val obj = json(raw)
        when {
            obj?.optBoolean("ok") == true -> speak("Typed into ${obj.optString("label").ifBlank { field }}. The value is ${obj.optString("value")}.")
            obj?.optString("reason") == "ambiguous" -> offerChoices(obj)
            else -> speak("I tried to type into $field and could not find it.")
        }
    }

    private fun choose(option: String, field: String) {
        driver.eval(PageScripts.selectOption(option, field)) { raw ->
            val obj = json(raw)
            when {
                obj?.optBoolean("ok") == true -> speak("Selected ${obj.optString("value")}.")
                obj?.optString("reason") == "ambiguous" -> offerChoices(obj)
                else -> speak("I tried to select $option and could not find it.")
            }
        }
    }

    private fun tick(query: String, on: Boolean) {
        driver.eval(PageScripts.setChecked(query, on)) { raw ->
            val obj = json(raw)
            when {
                obj?.optBoolean("ok") == true -> speak("${if (on) "Ticked" else "Unticked"} $query. It is now ${obj.optString("value")}.")
                obj?.optString("reason") == "ambiguous" -> offerChoices(obj)
                else -> speak("I tried to ${if (on) "tick" else "untick"} $query and could not find it.")
            }
        }
    }

    private fun pageSearch(query: String) {
        driver.eval(PageScripts.pageSearch(query)) { raw ->
            if (jsonOk(raw)) speak("Searched this page for $query.")
            else {
                val host = hostOf(pageUrl).ifBlank { pageUrl }
                speak("I found no search box. Searching the web for site:$host $query.")
                research("site:$host $query", webOnly = true)
            }
        }
    }

    private fun submit() {
        driver.eval(PageScripts.SUBMIT) { raw ->
            if (jsonOk(raw)) speak("Submitted the form.")
            else speak("I tried to submit and found no form.")
        }
    }

    private fun slider(query: String, percent: Int?, delta: Int) {
        driver.eval(PageScripts.slider(query, percent, delta)) { raw ->
            val obj = json(raw)
            when {
                obj?.optBoolean("ok") == true -> speak("$query is now ${obj.optString("value")}.")
                obj?.optString("reason") == "ambiguous" -> offerChoices(obj)
                else -> speak("I tried to adjust $query and could not find that slider.")
            }
        }
    }

    private fun mute() {
        if (!driver.pageOpen) {
            stopSpeech()
            speak("Stopped.")
            return
        }
        driver.eval(PageScripts.media("mute")) { raw ->
            if (jsonOk(raw)) speak("Page media muted.")
            else {
                stopSpeech()
                speak("Stopped.")
            }
        }
    }

    private fun serpHostMatches(url: String): Boolean {
        val host = hostOf(url)
        if (pendingSiteSerp || pendingScoutSerp) {
            val engine = if (pendingSiteSerp) scoutSiteEngine else scoutChain.getOrNull(scoutChainIndex)
            return when (engine) {
                "Brave" -> host.contains("brave.")
                "Mojeek" -> host.contains("mojeek.")
                "Bing" -> host.contains("bing.")
                "DuckDuckGo" -> host.contains("duckduckgo.")
                else -> host.contains("google.")
            }
        }
        return when (serpStage) {
            0 -> host.contains("google.")
            1 -> host.contains("brave.")
            2 -> host.contains("mojeek.")
            3 -> host.contains("bing.")
            else -> host.contains("duckduckgo.")
        }
    }

    private fun media(action: String) {
        driver.eval(PageScripts.media(action)) { raw ->
            if (jsonOk(raw)) speak("Page media $action.")
            else speak("I tried to $action page media and found none.")
        }
    }

    private fun savePassage() {
        val body = lastChunk.ifBlank { pageText.take(700) }
        if (body.isBlank()) {
            speak("Nothing has been read to save.")
            return
        }
        val title = currentTopic.ifBlank { pageTitle.ifBlank { "Saved passage" } }
        speak("Saved. You now have ${notes.add(title, pageUrl, body)} notes.")
        dayResearch.add("section", title, body, pageUrl)
    }

    private fun savePage() {
        if (pageText.isBlank()) {
            speak("No page is open to save.")
            return
        }
        val title = currentTopic.ifBlank { pageTitle.ifBlank { "Saved page" } }
        speak("Saved this page. You now have ${notes.add(title, pageUrl, pageText)} notes.")
        dayResearch.add("page", title, pageText, pageUrl)
        extra.folders.add(
            uk.pixelinteractor.app.research.FolderStore.Item(
                title, pageUrl, pageText, hostOf(pageUrl).ifBlank { "page" },
                uk.pixelinteractor.app.research.FolderStore.stamp(), extra.folders.current,
                AnswerCapture.subjectOf(title, pageText),
                uk.pixelinteractor.app.research.FolderStore.typeOf(pageUrl, pageText),
                uk.pixelinteractor.app.research.FolderStore.labelOf(pageText)
            )
        )
        extra.currentDocText = pageText
        extra.currentDocTitle = title
    }

    private fun remember(text: String) {
        speak("Remembered. You now have ${notes.add(pageTitle.ifBlank { "Note" }, pageUrl, text)} notes.")
    }

    private fun changeVolume(delta: Int, absolute: Int?, percent: Boolean): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = when {
            absolute == null -> (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + delta).coerceIn(0, max)
            percent -> ((absolute / 100.0) * max).toInt().coerceIn(0, max)
            else -> absolute.coerceIn(0, max)
        }.coerceAtLeast(1)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        return "Volume is now $target of $max."
    }

    private fun landedSpeech(): String {
        val chunk = pageText.take(700).trim()
        lastChunk = chunk
        lastChunkStart = 0
        lastChunkEnd = chunk.length
        val where = pageTitle.ifBlank { pageUrl }
        return if (chunk.isBlank()) "Opened $where. I could not read the page text yet."
        else "Opened $where. $chunk"
    }

    private fun spokenResults(hits: List<ResearchSearch.Hit>): String {
        return hits.mapIndexed { i, hit -> "${i + 1}. ${hit.title}, ${hit.source}" }.joinToString(". ")
    }

    private fun helpText(): String {
        return "Say search, curator, news, or entertainment, then your question, then end all. Full stop finishes one part. Ordinary commands need neither. Say scratch that to throw a question away. You can say PDF only, make it exact, keep reading, pause reading, carry on, save this page, remember that, join next pages, gather today's research, or find a topic on YouTube."
    }

    private fun hostOf(url: String): String {
        return try {
            URI(url).host.orEmpty().lowercase()
        } catch (_: Exception) {
            ""
        }
    }

    private fun json(raw: String): JSONObject? = try {
        JSONObject(raw)
    } catch (_: Exception) {
        null
    }

    private fun jsonOk(raw: String): Boolean = json(raw)?.optBoolean("ok") == true

    private fun choices(obj: JSONObject): String {
        val array = obj.optJSONArray("choices") ?: return ""
        return (0 until array.length()).joinToString(", ") { array.optString(it) }
    }
}
