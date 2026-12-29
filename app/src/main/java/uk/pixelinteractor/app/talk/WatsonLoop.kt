package uk.pixelinteractor.app.talk

import uk.pixelinteractor.app.research.PlaylistStore
import uk.pixelinteractor.app.scout.LoopDictation
import uk.pixelinteractor.app.scout.LoopEntry
import uk.pixelinteractor.app.scout.LoopGate
import uk.pixelinteractor.app.scout.LoopPunct
import uk.pixelinteractor.app.scout.PlaylistName
import uk.pixelinteractor.app.scout.SearchQuery
import java.io.File

class WatsonLoop(dir: File) {
    val dictation = LoopDictation()
    val playlists = PlaylistStore(File(dir, "watson_playlists.json"))
    val notes = TalkNotes(File(dir, "watson_notes.txt"))
    val day = DayResearch(dir)

    var resultsOpen = false
    var mediaPlaying = false
    var currentTopic = ""
    var pageTitle = ""
    var pageUrl = ""
    var pageText = ""
    var lastChunk = ""
    var lastYoutubeTitle = ""
    var lastYoutubeUrl = ""
    var lastYoutubeId = ""
    var youtubeHits: List<Pair<String, String>> = emptyList()
    var scoutHits: List<ResearchSearch.Hit> = emptyList()
    var lastBuilt: SearchQuery.Built? = null
    var researchUrl = ""
    var researchText = ""
    var researchSection = 0
    var researchListMode = ""
    var searchRunning = false

    data class Outcome(
        val handled: Boolean,
        val ignored: Boolean = false,
        val speak: String = "",
        val command: String = "",
        val search: SearchQuery.Built? = null,
        val news: Boolean = false,
        val curator: List<String> = emptyList(),
        val playlistName: String = "",
        val savedPage: File? = null,
        val dayDocument: String = "",
        val restoreResearch: Boolean = false,
        val cancelSearch: Boolean = false,
        val interrupt: Boolean = false
    )

    fun hear(raw: String, spoken: Boolean = true): Outcome {
        val heard = if (spoken) LoopEntry.spoken(dictation, raw, resultsOpen, mediaPlaying)
        else LoopEntry.typed(dictation, raw, resultsOpen)
        if (!heard.accepted) return Outcome(handled = spoken, ignored = spoken)
        val speaks = mutableListOf<String>()
        var last = Outcome(handled = false)
        for (turn in heard.turns.ifEmpty { listOf(heard.turn) }) {
            if (turn.speak.isNotBlank()) speaks += turn.speak
            last = apply(turn)
            if (last.search != null || last.curator.isNotEmpty() || last.restoreResearch) break
        }
        return last.copy(speak = (speaks + last.speak).filter { it.isNotBlank() }.joinToString(" "))
    }

    private fun apply(turn: LoopDictation.Turn): Outcome {
        return when (turn.kind) {
            LoopDictation.Kind.IGNORE -> Outcome(true, ignored = true)
            LoopDictation.Kind.SPEAK, LoopDictation.Kind.GREET, LoopDictation.Kind.DISCARD ->
                Outcome(true, speak = turn.speak)
            LoopDictation.Kind.NOTE -> {
                notes.add(currentTopic.ifBlank { "Note" }, pageUrl, turn.text)
                day.add("note", currentTopic, turn.text, pageUrl)
                Outcome(true, speak = "Remembered.")
            }
            LoopDictation.Kind.SEARCH, LoopDictation.Kind.NEWS, LoopDictation.Kind.ENTERTAINMENT -> {
                val built = SearchQuery.build(turn.text, preference = turn.preference.ifBlank { dictation.preference }, news = turn.news)
                lastBuilt = built
                currentTopic = built.topic.ifBlank { built.spoken }
                day.add("question", currentTopic, built.spoken)
                searchRunning = true
                Outcome(true, search = built, news = turn.news, cancelSearch = true, speak = "Searching for ${built.spoken.ifBlank { built.query }}.")
            }
            LoopDictation.Kind.CURATOR -> {
                val topics = LoopGate.splitCurator(turn.text)
                searchRunning = true
                Outcome(true, curator = topics, cancelSearch = true, speak = "Searching ${topics.size} items: ${topics.joinToString(", ")}.")
            }
            LoopDictation.Kind.REFINE, LoopDictation.Kind.IMMEDIATE -> {
                val last = lastBuilt ?: return Outcome(true, speak = "There is no last search to refine.")
                val built = if (LoopPunct.normal(turn.text) == "make it exact") SearchQuery.makeExact(last)
                else SearchQuery.build(last.topic + " " + turn.text, preference = dictation.preference, news = last.news, lastQuery = last.topic)
                lastBuilt = built
                searchRunning = true
                Outcome(true, search = built, news = built.news, cancelSearch = true)
            }
            LoopDictation.Kind.COMMAND -> command(turn.text)
        }
    }

    fun command(raw: String): Outcome {
        val text = LoopPunct.commandForm(raw)
        val lower = LoopPunct.normal(text)
        playlist(text)?.let { return it }
        if (lower == "back to research") {
            mediaPlaying = false
            resultsOpen = scoutHits.isNotEmpty()
            return Outcome(true, restoreResearch = true, speak = "Back to research.", command = "back to research")
        }
        if (lower == "save this page") {
            if (pageText.isBlank()) return Outcome(true, speak = "No page is open to save.")
            val title = currentTopic.ifBlank { pageTitle.ifBlank { "Saved page" } }
            notes.add(title, pageUrl, pageText)
            val file = day.add("page", title, pageText, pageUrl)
            return Outcome(true, savedPage = file, speak = "Saved this page.")
        }
        if (lower == "save this") {
            val body = lastChunk.ifBlank { pageText }
            if (body.isBlank()) return Outcome(true, speak = "Nothing has been read to save.")
            val title = currentTopic.ifBlank { pageTitle.ifBlank { "Saved passage" } }
            notes.add(title, pageUrl, body)
            val file = day.add("section", title, body, pageUrl)
            return Outcome(true, savedPage = file, speak = "Saved.")
        }
        if (lower == "gather today's research" || lower == "gather todays research") {
            val file = day.gather(notes)
            return Outcome(true, dayDocument = file.readText(), speak = day.spokenSummary(file))
        }
        if (LoopPunct.isInterrupt(text)) {
            return Outcome(true, interrupt = true, command = lower, cancelSearch = lower == "stop")
        }
        if (lower.startsWith("keep ")) {
            val number = PlaylistName.number(lower.removePrefix("keep ").trim())
            return Outcome(true, command = if (number != null) "keep $number" else text)
        }
        return Outcome(handled = false, command = text)
    }

    private fun playlist(text: String): Outcome? {
        val value = text.trim()
        Regex("""(?i)^(?:create a new playlist called|create playlist)\s+(.+)$""").find(value)?.let {
            val name = PlaylistName.clean(it.groupValues[1])
            val (playlist, created) = playlists.create(name)
            return Outcome(true, playlistName = playlist.name, speak = if (created) "Created ${playlist.name}." else "${playlist.name} already exists.")
        }
        Regex("""(?i)^(?:add this to|put this in)\s+(.+)$""").find(value)?.let {
            val name = PlaylistName.clean(it.groupValues[1])
            if (lastYoutubeUrl.isBlank()) return Outcome(true, playlistName = name, speak = "Nothing is selected to add.")
            playlists.add(name, PlaylistStore.Item(lastYoutubeTitle.ifBlank { "Track" }, watchUrl(lastYoutubeUrl), lastYoutubeId))
            return Outcome(true, playlistName = playlists.find(name)?.name ?: name, speak = "Added to $name.")
        }
        Regex("""(?i)^add\s+(\S+)\s+to\s+(.+)$""").find(value)?.let {
            val number = PlaylistName.number(it.groupValues[1]) ?: return@let
            val name = PlaylistName.clean(it.groupValues[2])
            val hit = youtubeHits.getOrNull(number - 1)
            if (hit == null) return Outcome(true, playlistName = name, speak = "There is no YouTube result $number.")
            playlists.add(name, PlaylistStore.Item(hit.first, watchUrl(hit.second), hit.second.substringAfter("v=").take(11)))
            return Outcome(true, playlistName = playlists.find(name)?.name ?: name, speak = "Added ${hit.first} to $name.")
        }
        if (LoopPunct.normal(value) == "list my playlists") {
            return Outcome(true, speak = playlists.listSpoken())
        }
        Regex("""(?i)^(?:play|open)\s+(.+)$""").find(value)?.let {
            if (!LoopPunct.normal(value).contains("playlist") && !it.groupValues[1].lowercase().startsWith("my ")) return@let
            val name = PlaylistName.clean(it.groupValues[1])
            val playlist = playlists.find(name)
            return Outcome(true, playlistName = playlist?.name ?: name, speak = if (playlist == null) "I could not find a playlist called $name." else "Playing ${playlist.name}.")
        }
        Regex("""(?i)^remove this from\s+(.+)$""").find(value)?.let {
            val name = PlaylistName.clean(it.groupValues[1])
            val removed = playlists.remove(name, watchUrl(lastYoutubeUrl))
            return Outcome(true, playlistName = name, speak = if (removed) "Removed from $name." else "That item is not in $name.")
        }
        Regex("""(?i)^what(?:'s|s) in\s+(.+)$""").find(value)?.let {
            val name = PlaylistName.clean(it.groupValues[1])
            return Outcome(true, playlistName = playlists.find(name)?.name ?: name, speak = playlists.spokenItems(name))
        }
        return null
    }

    fun watchUrl(raw: String): String {
        val id = Regex("""(?:v=|youtu\.be/|embed/)([A-Za-z0-9_-]{11})""").find(raw)?.groupValues?.get(1)
            ?: raw.takeIf { it.length == 11 }
        return if (id != null && id.length == 11) "https://www.youtube.com/watch?v=$id" else raw
    }

    fun rememberPlace(url: String, text: String, section: Int, listMode: String) {
        researchUrl = url
        researchText = text
        researchSection = section
        researchListMode = listMode
    }
}
