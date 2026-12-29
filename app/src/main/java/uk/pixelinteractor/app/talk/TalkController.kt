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
    private var expectedUntil = 0L
    var statusOnly: ((String) -> Unit)? = null

    fun onExternal(url: String) {
        speak("That link is not a web page. I did not open $url.")
    }

    fun onLoadError(message: String) {
        if (pendingSerpQuery.isNotBlank()) {
            advanceSerp("timeout")
            return
        }
        speak(message)
    }

    fun onPage(snapshot: PageDriver.Snapshot) {
        pageTitle = snapshot.title
        pageUrl = snapshot.url
        pageText = snapshot.text
        headings = snapshot.headings
        links = snapshot.links
        if (pendingSerpQuery.isNotBlank()) {
            if (serpHostMatches(snapshot.url)) handleSerpPage(serpGeneration)
            return
        }
        if (snapshot.url == lastSpokenUrl) return
        lastSpokenUrl = snapshot.url
        lastChunkStart = 0
        lastChunkEnd = 0
        listMode = ""
        speak(landedSpeech())
    }

    fun hear(raw: String, spoken: Boolean = false) {
        val text = raw.trim()
        if (text.isBlank()) {
            if (!spoken) speak("I did not hear anything. Talk to Watson and try again.")
            return
        }
        cancelSerp()
        val fallback = TalkCommands.scoutFallback(text, driver.pageOpen, listMode.isNotBlank())
        if (fallback != null) {
            val expected = consumeExpected()
            if (spoken && !spokenFallbackAllowed(text, expected)) {
                statusOnly?.invoke("Ignored")
                return
            }
            scout(fallback)
            return
        }
        val command = TalkCommands.parse(text)
        if (command.kind != TalkCommands.Kind.PICK) lastClear = false
        if (command.kind == TalkCommands.Kind.RESEARCH) {
            val expected = consumeExpected()
            if (spoken && !uk.pixelinteractor.app.scout.ScoutGate.acceptsSpoken(text, expected)) {
                statusOnly?.invoke("Ignored")
                return
            }
            scout(command.argument.ifBlank { text })
            return
        }
        when (command.kind) {
            TalkCommands.Kind.STOP -> {
                stopSpeech()
                speak("Stopped.")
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
                if (lastScoutQuery.isBlank()) "No scout search is open. Say search Google and the topic to try the web."
                else "The last scout query was $lastScoutQuery on $lastScoutEngine. Say search Google and the topic to try the web."
            )
            TalkCommands.Kind.GO_TO -> goTo(command.argument)
            TalkCommands.Kind.WEB_SEARCH -> research(command.argument, webOnly = true)
            TalkCommands.Kind.BACK -> if (driver.back()) speak("Going back.") else speak("There is no previous page.")
            TalkCommands.Kind.FORWARD -> if (driver.forward()) speak("Going forward.") else speak("There is no next page.")
            TalkCommands.Kind.RELOAD -> {
                if (!needPage()) return
                lastSpokenUrl = ""
                driver.reload()
                speak("Reloading.")
            }
            TalkCommands.Kind.NEXT -> withPage { readChunk(1) }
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

    private fun scout(raw: String) {
        val filters = CurationEngine.parse(raw)
        val phrase = if (filters.parseError == "A filter trigger had no words after it.") raw else raw
        val usable = if (filters.parseError.isNotBlank() && filters.parseError != "A filter trigger had no words after it.") {
            speak(filters.parseError)
            return
        } else if (filters.parseError.isNotBlank()) CurationEngine.Filters(phrase) else filters
        val built = uk.pixelinteractor.app.scout.ScoutGate.buildQuery(usable.query.ifBlank { phrase })
        val query = built.searchText().ifBlank { phrase }
        lastScoutQuery = query
        speak("Searching for $query.")
        onBusy(true)
        background {
            try {
                val report = uk.pixelinteractor.app.scout.ScoutSearch.run(usable.query.ifBlank { phrase }, usable, openAlexKey(), rules, lastScoutQuery)
                main.post {
                    lastScoutEngine = report.engine
                    lastScoutQuery = report.query
                    if (report.needsWebPage || report.hits.isEmpty()) {
                        startSerp(report.query, usable, webOnly = true, goTo = false, scout = true)
                        return@post
                    }
                    onBusy(false)
                    scoutHits = report.hits
                    scoutOffset = 0
                    showScoutPage()
                }
            } catch (e: Exception) {
                main.post {
                    onBusy(false)
                    speak("The scout search failed. ${e.message ?: "No details."}")
                }
            }
        }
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
        speak(spoken + " Say a number to open it." + more)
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
            speak("Opening ${TalkCommands.spokenAddress(cleaned)}.")
            driver.open(TalkCommands.domainUrl(cleaned))
            return
        }
        NamedSites.match("go to $cleaned")?.let {
            speak("Opening ${it.name}.")
            driver.open(it.url)
            return
        }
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
        speak("Web results were missing. Loading the search page.")
        driver.open(ResearchSearch.googleUrl(pendingSerpQuery))
        armSerpTimeout(serpGeneration)
        armSerpBound(serpGeneration)
    }

    private fun armSerpTimeout(generation: Int) {
        main.postDelayed({
            if (generation == serpGeneration && pendingSerpQuery.isNotBlank()) {
                advanceSerp("timeout")
            }
        }, 10000)
    }

    private fun cancelSerp() {
        if (pendingSerpQuery.isBlank()) return
        pendingSerpQuery = ""
        pendingGoTo = false
        serpGeneration += 1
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
            val relevant = uk.pixelinteractor.app.research.WebSearch.keepEngine(
                hits.map { uk.pixelinteractor.app.research.WebSearch.Hit(it.first, it.second, "") },
                uk.pixelinteractor.app.scout.ScoutSearch.relevanceQuery(query)
            )
            if (relevant.isEmpty()) {
                advanceSerp("empty")
                return@extractSerp
            }
            finishSerp(relevant.map { it.title to it.url }, query)
        }
    }

    private fun advanceSerp(reason: String) {
        if (pendingSerpQuery.isBlank()) return
        if (serpStage >= 4) {
            val leftover = results
            val query = pendingSerpQuery
            val goTo = pendingGoTo
            pendingSerpQuery = ""
            pendingGoTo = false
            val scout = pendingScoutSerp
            pendingScoutSerp = false
            if (scout) {
                background {
                    val web = uk.pixelinteractor.app.scout.ScoutSearch.webFallback(query, pendingFilters, rules)
                    main.post {
                        onBusy(false)
                        if (web.isEmpty()) {
                            speak("I tried Google, Brave, Mojeek, Bing, DuckDuckGo and web search for $query and they returned no results.")
                        } else {
                            scoutHits = web
                            scoutOffset = 0
                            lastScoutEngine = "web"
                            showScoutPage()
                        }
                    }
                }
                return
            }
            onBusy(false)
            if (goTo) {
                speak("The site could not be found.")
            } else if (leftover.isNotEmpty()) {
                results = leftover.take(5)
                listMode = "results"
                speak("Web results were unavailable. " + spokenResults(results) + " Say a number to open it.")
            } else {
                speak("I tried Google, Brave, Mojeek, Bing and DuckDuckGo for $query and they returned no results.")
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
        val curated = if (pendingScoutSerp) {
            uk.pixelinteractor.app.scout.ScoutSearch.filterScout(pool, pendingFilters, rules)
        } else {
            ResearchSearch.curateHits(pool, pendingFilters, rules, pendingSerpWebOnly).first
        }
        val scout = pendingScoutSerp
        pendingScoutSerp = false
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
        if (scout) {
            scoutHits = curated
            scoutOffset = 0
            lastScoutEngine = "web"
            showScoutPage()
        } else {
            showResults(curated, "")
        }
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
        }, 45000)
    }

    private fun pick(number: Int) {
        val index = number - 1
        when (listMode) {
            "results" -> {
                val hit = if (scoutHits.isNotEmpty()) scoutHits.getOrNull(index) else results.getOrNull(index)
                if (hit == null) speak("There is no result $number.")
                else {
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
            speak("Opening ${hit.title}.")
            driver.open(hit.url)
        } else {
            driver.eval(PageScripts.clickIndex(hit.index)) { raw ->
                afterClick(raw, hit.title)
            }
        }
    }

    private fun readChunk(direction: Int) {
        if (pageText.isBlank()) {
            speak("No page is open to read.")
            return
        }
        val start = if (direction < 0) {
            (lastChunkStart - 700).coerceAtLeast(0)
        } else {
            lastChunkEnd
        }
        if (direction > 0 && start >= pageText.length) {
            speak("That is the end of the page.")
            return
        }
        val end = (start + 700).coerceAtMost(pageText.length)
        lastChunkStart = start
        lastChunkEnd = end
        lastChunk = pageText.substring(start, end).trim()
        speak(lastChunk.ifBlank { "That is the end of the page." })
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
        speak("Saved. You now have ${notes.add(pageTitle.ifBlank { "Saved passage" }, pageUrl, body)} notes.")
    }

    private fun savePage() {
        if (pageText.isBlank()) {
            speak("No page is open to save.")
            return
        }
        speak("Saved this page. You now have ${notes.add(pageTitle.ifBlank { "Saved page" }, pageUrl, pageText)} notes.")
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
        return "You can say go to a site, search the web, new search, more results, links, click a name, type into a box, tick, submit, next, go back, headings, volume up, save this, or read my notes."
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
