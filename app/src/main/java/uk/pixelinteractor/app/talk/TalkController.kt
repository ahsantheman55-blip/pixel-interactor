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

class TalkController(
    private val context: Context,
    private val driver: PageDriver,
    private val notes: TalkNotes,
    private val rules: RuleBook,
    private val speak: (String) -> Unit,
    private val stopSpeech: () -> Unit,
    private val background: ((() -> Unit) -> Unit)
) {
    private val main = Handler(Looper.getMainLooper())
    private var results: List<ResearchSearch.Hit> = emptyList()
    private var links: List<PageDriver.Link> = emptyList()
    private var headings: List<String> = emptyList()
    private var choices: List<String> = emptyList()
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
    private var serpStage = 0
    private var pendingType = ""
    private var lastSpokenUrl = ""

    fun onLoadError(message: String) {
        speak(message)
    }

    fun onPage(snapshot: PageDriver.Snapshot) {
        pageTitle = snapshot.title
        pageUrl = snapshot.url
        pageText = snapshot.text
        headings = snapshot.headings
        links = snapshot.links
        if (pendingSerpQuery.isNotBlank()) {
            handleSerpPage()
            return
        }
        if (snapshot.url == lastSpokenUrl) return
        lastSpokenUrl = snapshot.url
        lastChunkStart = 0
        lastChunkEnd = 0
        speak(landedSpeech())
    }

    fun hear(raw: String) {
        val text = raw.trim()
        if (text.isBlank()) {
            speak("I did not hear anything. Talk to Watson and try again.")
            return
        }
        val command = TalkCommands.parse(text)
        when (command.kind) {
            TalkCommands.Kind.STOP -> {
                stopSpeech()
                speak("Stopped.")
            }
            TalkCommands.Kind.GO_TO -> goTo(command.argument)
            TalkCommands.Kind.WEB_SEARCH -> research(command.argument, webOnly = true)
            TalkCommands.Kind.BACK -> if (driver.back()) speak("Going back.") else speak("There is no previous page.")
            TalkCommands.Kind.FORWARD -> if (driver.forward()) speak("Going forward.") else speak("There is no next page.")
            TalkCommands.Kind.RELOAD -> {
                if (!needPage()) return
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
            TalkCommands.Kind.CLEAR -> withPage { type("", command.argument) }
            TalkCommands.Kind.PAGE_SEARCH -> withPage { pageSearch(command.argument) }
            TalkCommands.Kind.SUBMIT -> withPage { submit() }
            TalkCommands.Kind.SET_SLIDER -> withPage { slider(command.argument, command.number, 0) }
            TalkCommands.Kind.INCREASE -> withPage { slider(command.argument, null, 1) }
            TalkCommands.Kind.DECREASE -> withPage { slider(command.argument, null, -1) }
            TalkCommands.Kind.PAGE_VOLUME_UP -> withPage { media("up") }
            TalkCommands.Kind.PAGE_VOLUME_DOWN -> withPage { media("down") }
            TalkCommands.Kind.PLAY -> withPage { media("play") }
            TalkCommands.Kind.PAUSE -> withPage { media("pause") }
            TalkCommands.Kind.VOLUME_UP -> speak(changeVolume(1, null))
            TalkCommands.Kind.VOLUME_DOWN -> speak(changeVolume(-1, null))
            TalkCommands.Kind.SET_VOLUME -> speak(changeVolume(0, command.number))
            TalkCommands.Kind.SAVE_THIS -> savePassage()
            TalkCommands.Kind.SAVE_PAGE -> savePage()
            TalkCommands.Kind.REMEMBER -> remember(command.argument)
            TalkCommands.Kind.READ_NOTES -> speak(notes.readAloud())
            TalkCommands.Kind.DELETE_NOTE -> speak(if (notes.deleteLast()) "Deleted the last note." else "There is no note to delete.")
            TalkCommands.Kind.PICK -> pick(command.number)
            TalkCommands.Kind.RESEARCH -> research(command.argument.ifBlank { text }, webOnly = false)
        }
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
        if (driver.pageOpen) {
            driver.refresh { snap ->
                links = snap?.links ?: links
                val match = links.firstOrNull { it.title.contains(target, true) }
                if (match != null) clickLink(match) else openNamedOrSearch(target)
            }
            return
        }
        openNamedOrSearch(target)
    }

    private fun openNamedOrSearch(target: String) {
        if (TalkCommands.looksLikeDomain(target)) {
            speak("Opening ${TalkCommands.spokenAddress(target)}.")
            driver.open(TalkCommands.domainUrl(target))
            return
        }
        NamedSites.match("go to $target")?.let {
            speak("Opening ${it.name}.")
            driver.open(it.url)
            return
        }
        speak("Looking up $target.")
        background {
            try {
                val web = ResearchSearch.search(target, CurationEngine.Filters(target), rules, webOnly = true).first
                main.post {
                    val top = web.firstOrNull()
                    if (top != null) {
                        speak("Opening ${top.title}.")
                        driver.open(top.url)
                    } else {
                        startSerp(target, webOnly = true, goTo = true)
                    }
                }
            } catch (e: Exception) {
                main.post { speak("I could not look up $target. ${e.message ?: "The search failed."}") }
            }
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
                    if (webMissing) {
                        results = hits
                        startSerp(query, webOnly, goTo = false)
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
        results = hits.take(5)
        listMode = "results"
        speak(spokenResults(results) + " Say a number to open it. $report".trim())
    }

    private fun startSerp(query: String, webOnly: Boolean, goTo: Boolean) {
        pendingSerpQuery = query
        pendingSerpWebOnly = webOnly
        pendingGoTo = goTo
        serpStage = 0
        speak("Web results were missing. Loading the search page.")
        driver.open(ResearchSearch.googleUrl(query))
    }

    private fun handleSerpPage() {
        val query = pendingSerpQuery
        driver.extractSerp { consent, hits ->
            if (consent) {
                main.postDelayed({ handleSerpPage() }, 900)
                return@extractSerp
            }
            if (hits.isEmpty() && serpStage < 2) {
                serpStage += 1
                val next = if (serpStage == 1) ResearchSearch.bingUrl(query) else ResearchSearch.duckUrl(query)
                driver.open(next)
                return@extractSerp
            }
            pendingSerpQuery = ""
            if (hits.isEmpty()) {
                speak("I loaded the search pages for $query but could not read results from them.")
                return@extractSerp
            }
            val webHits = hits.take(5).map { ResearchSearch.Hit(it.first, it.second, "", "web") }
            if (pendingGoTo) {
                pendingGoTo = false
                speak("Opening ${webHits.first().title}.")
                driver.open(webHits.first().url)
                return@extractSerp
            }
            val merged = if (pendingSerpWebOnly) webHits else (webHits.take(2) + results.filter { it.source != "web" }).take(5)
            showResults(merged, "")
        }
    }

    private fun pick(number: Int) {
        val index = number - 1
        when (listMode) {
            "results" -> {
                val hit = results.getOrNull(index)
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
            "choices" -> {
                val choice = choices.getOrNull(index)
                if (choice == null) speak("There is no choice $number.")
                else click(choice)
            }
            "boxes" -> {
                driver.eval(PageScripts.typeIndex(pendingType, index)) { raw ->
                    speakTyped(raw, "box $number")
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
                val after = obj.optString("after")
                lastChunk = after.ifBlank { obj.optString("text") }
                speak("Heading $number. ${obj.optString("text")}. $after".trim())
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
        choices = if (array == null) emptyList() else (0 until array.length()).map { array.optString(it) }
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
            if (obj?.optBoolean("ok") == true) speak("Selected ${obj.optString("value")}.")
            else speak("I tried to select $option and could not find it.")
        }
    }

    private fun tick(query: String, on: Boolean) {
        driver.eval(PageScripts.setChecked(query, on)) { raw ->
            val obj = json(raw)
            if (obj?.optBoolean("ok") == true) speak("${if (on) "Ticked" else "Unticked"} $query. It is now ${obj.optString("value")}.")
            else speak("I tried to ${if (on) "tick" else "untick"} $query and could not find it.")
        }
    }

    private fun pageSearch(query: String) {
        driver.eval(PageScripts.pageSearch(query)) { raw ->
            if (jsonOk(raw)) speak("Searched this page for $query.")
            else speak("I tried to search this page for $query and found no search box.")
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
            if (obj?.optBoolean("ok") == true) speak("$query is now ${obj.optString("value")}.")
            else speak("I tried to adjust $query and could not find that slider.")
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

    private fun changeVolume(delta: Int, absolute: Int?): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val next = if (absolute != null) absolute.coerceIn(0, max) else (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + delta).coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        return "Volume is now $next of $max."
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
