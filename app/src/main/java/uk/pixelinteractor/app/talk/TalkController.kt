package uk.pixelinteractor.app.talk

import android.content.Context
import android.media.AudioManager
import org.json.JSONObject
import uk.pixelinteractor.app.research.CurationEngine
import uk.pixelinteractor.app.research.RequestCleaner
import uk.pixelinteractor.app.research.RuleBook
import java.io.File

class TalkController(
    private val context: Context,
    private val driver: PageDriver,
    private val notes: TalkNotes,
    private val rules: RuleBook,
    private val speak: (String) -> Unit,
    private val background: ((() -> Unit) -> Unit)
) {
    private var results: List<ResearchSearch.Hit> = emptyList()
    private var links: List<Pair<String, String>> = emptyList()
    private var headings: List<String> = emptyList()
    private var linkOffset = 0
    private var readOffset = 0
    private var lastChunk = ""
    private var listMode = ""
    private var pageText = ""
    private var pageTitle = ""
    private var pageUrl = ""
    private var pendingSerpQuery = ""

    fun onPage(snapshot: PageDriver.Snapshot) {
        pageTitle = snapshot.title
        pageUrl = snapshot.url
        pageText = snapshot.text
        headings = snapshot.headings
        links = snapshot.links
        readOffset = 0
        if (pendingSerpQuery.isNotBlank()) {
            val query = pendingSerpQuery
            pendingSerpQuery = ""
            driver.extractSerp { hits ->
                if (hits.isEmpty()) {
                    speak("I loaded the search page for $query but could not read results from it.")
                } else {
                    results = hits.take(5).map { ResearchSearch.Hit(it.first, it.second, "", "web") }
                    listMode = "results"
                    speak(spokenResults(results) + " Say a number to open it.")
                }
            }
            return
        }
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
            TalkCommands.Kind.GO_TO -> goTo(command.argument)
            TalkCommands.Kind.WEB_SEARCH -> research(command.argument, webOnly = true)
            TalkCommands.Kind.BACK -> if (driver.back()) speak("Going back.") else speak("There is no previous page.")
            TalkCommands.Kind.FORWARD -> if (driver.forward()) speak("Going forward.") else speak("There is no next page.")
            TalkCommands.Kind.RELOAD -> {
                driver.reload()
                speak("Reloading.")
            }
            TalkCommands.Kind.NEXT -> readChunk(1)
            TalkCommands.Kind.PREVIOUS -> readChunk(-1)
            TalkCommands.Kind.AGAIN -> speak(lastChunk.ifBlank { "Nothing has been read yet." })
            TalkCommands.Kind.HEADINGS -> speakHeadings()
            TalkCommands.Kind.JUMP_HEADING -> jumpHeading(command.number)
            TalkCommands.Kind.LINKS -> speakLinks(reset = true)
            TalkCommands.Kind.MORE_LINKS -> speakLinks(reset = false)
            TalkCommands.Kind.CLICK -> click(command.argument)
            TalkCommands.Kind.FORM -> speakForm()
            TalkCommands.Kind.TYPE -> type(command.argument, "")
            TalkCommands.Kind.TYPE_INTO -> type(command.argument, command.target)
            TalkCommands.Kind.CHOOSE -> choose(command.argument, "")
            TalkCommands.Kind.SELECT_FROM -> choose(command.argument, command.target)
            TalkCommands.Kind.TICK -> tick(command.argument, true)
            TalkCommands.Kind.UNTICK -> tick(command.argument, false)
            TalkCommands.Kind.CLEAR -> type("", command.argument)
            TalkCommands.Kind.PAGE_SEARCH -> pageSearch(command.argument)
            TalkCommands.Kind.SUBMIT -> submit()
            TalkCommands.Kind.SET_SLIDER -> slider(command.argument, command.number, 0)
            TalkCommands.Kind.INCREASE -> slider(command.argument, null, 1)
            TalkCommands.Kind.DECREASE -> slider(command.argument, null, -1)
            TalkCommands.Kind.PAGE_VOLUME_UP -> media("up")
            TalkCommands.Kind.PAGE_VOLUME_DOWN -> media("down")
            TalkCommands.Kind.PLAY -> media("play")
            TalkCommands.Kind.PAUSE -> media("pause")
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

    private fun goTo(target: String) {
        if (TalkCommands.looksLikeDomain(target)) {
            speak("Opening ${TalkCommands.spokenAddress(target)}.")
            driver.open(TalkCommands.domainUrl(target))
            return
        }
        speak("Searching for $target.")
        background {
            val hits = ResearchSearch.search(target, CurationEngine.Filters(target), rules).first
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                val top = hits.firstOrNull()
                if (top == null) {
                    speak("I searched for $target and found no page to open.")
                } else {
                    speak("Opening ${top.title}.")
                    driver.open(top.url)
                }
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
            val (hits, report) = ResearchSearch.search(query, filters, rules)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (hits.isEmpty() && ResearchSearch.webEmpty(query)) {
                    pendingSerpQuery = query
                    speak("The web scrape returned nothing. Loading the search page.")
                    driver.open(ResearchSearch.serpUrl(query))
                    return@post
                }
                if (hits.isEmpty()) {
                    speak("I searched for $query and found no results.")
                    return@post
                }
                results = hits.take(5)
                listMode = "results"
                speak(spokenResults(results) + " Say a number to open it. $report".trim())
            }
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
                if (hit == null || hit.second.isBlank()) speak("There is no link $number.")
                else {
                    speak("Opening ${hit.first}.")
                    driver.open(hit.second)
                }
            }
            "headings" -> jumpHeading(number)
            else -> speak("There is no numbered list open. Say links, or search for a topic.")
        }
    }

    private fun readChunk(direction: Int) {
        if (pageText.isBlank()) {
            speak("No page is open to read.")
            return
        }
        if (direction < 0) readOffset = (readOffset - 700).coerceAtLeast(0)
        if (readOffset >= pageText.length) {
            speak("That is the end of the page.")
            return
        }
        val end = (readOffset + 700).coerceAtMost(pageText.length)
        lastChunk = pageText.substring(readOffset, end).trim()
        readOffset = end
        speak(lastChunk)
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
            val ok = jsonOk(raw)
            if (ok) speak("Heading $number. ${headings.getOrNull(number - 1).orEmpty()}")
            else speak("I could not find heading $number.")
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
        val spoken = slice.mapIndexed { i, link -> "${linkOffset + i + 1}. ${link.first}" }.joinToString(". ")
        linkOffset += slice.size
        speak("$spoken. Say a number to open it.")
    }

    private fun click(query: String) {
        driver.eval(PageScripts.click(query)) { raw ->
            val obj = json(raw)
            when {
                obj?.optBoolean("ok") == true -> speak("Clicked ${obj.optString("label").ifBlank { query }}.")
                obj?.optString("reason") == "ambiguous" -> speak("That matches more than one control: ${choices(obj)}. Say the name again more exactly.")
                else -> speak("I tried to click $query and could not find it.")
            }
        }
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
            when {
                obj?.optBoolean("ok") == true -> speak("Typed into ${obj.optString("label").ifBlank { "the box" }}. The value is ${obj.optString("value")}.")
                obj?.optString("reason") == "ambiguous" -> speak("That matches more than one box: ${choices(obj)}.")
                else -> speak("I tried to type into ${field.ifBlank { "the box" }} and could not find it.")
            }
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
            val obj = json(raw)
            if (obj?.optBoolean("ok") == true) speak("Searched this page for $query.")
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
            val obj = json(raw)
            if (obj?.optBoolean("ok") == true) speak("Page media $action.")
            else speak("I tried to $action page media and found none.")
        }
    }

    private fun savePassage() {
        val body = lastChunk.ifBlank { pageText.take(700) }
        if (body.isBlank()) {
            speak("Nothing has been read to save.")
            return
        }
        val count = notes.add(pageTitle.ifBlank { "Saved passage" }, pageUrl, body)
        speak("Saved. You now have $count notes.")
    }

    private fun savePage() {
        if (pageText.isBlank()) {
            speak("No page is open to save.")
            return
        }
        val count = notes.add(pageTitle.ifBlank { "Saved page" }, pageUrl, pageText)
        speak("Saved this page. You now have $count notes.")
    }

    private fun remember(text: String) {
        val count = notes.add(pageTitle.ifBlank { "Note" }, pageUrl, text)
        speak("Remembered. You now have $count notes.")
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
        readOffset = chunk.length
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
