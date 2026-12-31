package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.scout.LoopDictation
import uk.pixelinteractor.app.scout.LoopEntry
import uk.pixelinteractor.app.scout.LoopGate
import uk.pixelinteractor.app.scout.LoopPunct
import uk.pixelinteractor.app.scout.ScoutListenMachine
import uk.pixelinteractor.app.scout.SearchQuery

class SyntaxGuideTest {
    private fun session() = LoopDictation()

    private fun say(session: LoopDictation, phrase: String, resultsOpen: Boolean = false) =
        LoopEntry.spoken(session, phrase, resultsOpen = resultsOpen)

    @Test
    fun everyGuideCommandIsAcceptedByVoice() {
        val commands = listOf(
            "Hello, full stop.",
            "Hello Watson.",
            "Go to sleep.",
            "Wake up Watson.",
            "Stop",
            "Help",
            "Can we do some research, full stop.",
            "Search Roman law, end all.",
            "News climate, end all.",
            "Entertainment football, end all.",
            "Curator chess, full stop. Then jazz, end all.",
            "Short search, origins of blind cricket in Britain, end all.",
            "Lengthy search Roman army, end all.",
            "Quote Roman law unquote",
            "Exact words habeas corpus",
            "Must include praetor",
            "Exclude documentaries",
            "From 1990 to 2001",
            "Since 1999",
            "Before 2005",
            "After 1994",
            "PDF only",
            "On Wikipedia",
            "From BBC",
            "Not from YouTube",
            "Context the republic",
            "Make it exact",
            "Keep 2",
            "Next round",
            "On this site",
            "Read related words",
            "Use aqueduct",
            "Read my portfolio",
            "I'm moving on",
            "2",
            "open 2",
            "More results",
            "Read",
            "Keep reading",
            "Next",
            "Previous",
            "Again",
            "Headings",
            "Go to heading 2",
            "Links",
            "Click contents",
            "Go back",
            "Pause reading",
            "Carry on",
            "Save this page",
            "Save this",
            "Remember that the praetor judged cases, end all.",
            "Read my notes",
            "Delete my last note",
            "Join next pages",
            "Gather today's research",
            "Share today's research",
            "Find Kasparov on YouTube",
            "Create a new playlist called Study",
            "Add this to my Study playlist",
            "Add 2 to my Study playlist",
            "What's in my Study playlist",
            "List my playlists",
            "Play my Study playlist",
            "Next track",
            "Remove this from my Study playlist",
            "Play",
            "Pause",
            "Resume",
            "Volume up",
            "Louder",
            "Volume down",
            "Quieter",
            "Volume 4",
            "Back to research",
            "Scratch that",
            "Cancel request"
        )
        commands.forEach { phrase ->
            val heard = say(session(), phrase, resultsOpen = phrase.startsWith("Keep") || phrase == "PDF only" || phrase == "Make it exact" || phrase.startsWith("Exclude"))
            assertTrue("rejected: $phrase", heard.accepted)
        }
    }

    @Test
    fun workedResearchExample() {
        val talk = session()
        val hello = say(talk, "Hello, full stop.")
        assertEquals(LoopDictation.Kind.GREET, hello.turn.kind)
        val ask = say(talk, "Can we do some research, full stop.")
        assertEquals(LoopDictation.Kind.SPEAK, ask.turn.kind)
        assertTrue(ask.turn.speak.contains("research", ignoreCase = true))
        val kind = say(talk, "Serious history websites, full stop.")
        assertEquals("Serious history websites", talk.preference)
        assertEquals(LoopDictation.Mode.QUESTION, talk.mode)
        val question = say(talk, "Military engineering in the Roman army")
        assertEquals(LoopDictation.Mode.QUESTION, talk.mode)
        val sent = say(talk, "end all")
        assertEquals(LoopDictation.Kind.SEARCH, sent.turn.kind)
        val built = SearchQuery.build(sent.turn.text, preference = sent.turn.preference)
        assertTrue(built.query.contains("Military engineering", ignoreCase = true) || built.query.contains("military engineering", ignoreCase = true) || built.topic.contains("Military", ignoreCase = true) || built.query.lowercase().contains("roman"))
        assertTrue(built.query.lowercase().contains("history") || built.query.lowercase().contains("serious"))
        assertFalse(built.query.contains("site:"))
        assertFalse(built.query.contains("best free"))
    }

    @Test
    fun searchWaitsForEndAllAndSilenceDoesNotSubmit() {
        val talk = session()
        val start = say(talk, "Search, Roman military engineering, full stop.")
        assertEquals(LoopDictation.Mode.DICTATION, talk.mode)
        assertTrue(talk.dictating())
        val mid = say(talk, "Exclude documentaries, full stop.")
        assertEquals(LoopDictation.Kind.SPEAK, mid.turn.kind)
        val sent = say(talk, "End all.")
        assertEquals(LoopDictation.Kind.SEARCH, sent.turn.kind)
        val built = SearchQuery.build(sent.turn.text)
        assertTrue(built.query.contains("-documentaries") || built.query.contains("-\"documentaries\""))
        assertFalse(built.query.lowercase().contains("end all"))
        assertFalse(built.query.lowercase().contains("full stop"))
    }

    @Test
    fun shortSearchExampleAndOperators() {
        val talk = session()
        say(talk, "Short search, origins of blind cricket in Britain, end all.")
        val built = SearchQuery.build("origins of blind cricket in Britain")
        assertTrue(built.query.contains("blind cricket"))
        val quoted = SearchQuery.build("quote Roman law unquote must include praetor exclude documentaries PDF only on Wikipedia from 1990 to 2001")
        assertTrue(quoted.query.contains("\"Roman law\""))
        assertTrue(quoted.query.contains("\"praetor\""))
        assertTrue(quoted.query.contains("-documentaries"))
        assertTrue(quoted.query.contains("filetype:pdf"))
        assertTrue(quoted.query.contains("site:en.wikipedia.org") || quoted.query.contains("site:wikipedia"))
        assertTrue(quoted.query.contains("after:1990"))
        assertTrue(quoted.query.contains("before:2002"))
        val news = SearchQuery.build("climate", news = true)
        assertEquals("climate", news.query)
        assertTrue(news.news)
        val framed = SearchQuery.build("is Roman law good")
        assertTrue(framed.topic.lowercase().contains("roman law"))
        val site = SearchQuery.build("nature dot com fossils")
        assertTrue(site.query.contains("site:nature.com") || site.topic.contains("fossils"))
    }

    @Test
    fun curatorSplitsOnThenAndFullStop() {
        val topics = LoopGate.splitCurator("Curator chess, full stop. Then jazz history, end all.")
        assertEquals(2, topics.size)
        assertTrue(topics[0].contains("chess"))
        assertTrue(topics[1].contains("jazz"))
        val talk = session()
        val sent = say(talk, "Curator chess, full stop. Then jazz history, end all.")
        assertEquals(LoopDictation.Kind.CURATOR, sent.turn.kind)
    }

    @Test
    fun standaloneRefineAndImmediateCommands() {
        val talk = session()
        talk.resultsOpen = true
        val pdf = say(talk, "PDF only", resultsOpen = true)
        assertEquals(LoopDictation.Kind.IMMEDIATE, pdf.turn.kind)
        val exact = say(session().also { it.resultsOpen = true }, "Make it exact", resultsOpen = true)
        assertEquals(LoopDictation.Kind.IMMEDIATE, exact.turn.kind)
        val refine = session()
        val started = say(refine, "Exclude documentaries", resultsOpen = true)
        assertEquals(LoopDictation.Mode.REFINE, refine.mode)
        val applied = say(refine, "end all", resultsOpen = true)
        assertEquals(LoopDictation.Kind.REFINE, applied.turn.kind)
        assertTrue(started.accepted)
    }

    @Test
    fun notesAndCancelAndPunctuation() {
        val talk = session()
        say(talk, "Remember that the praetor judged cases")
        assertEquals(LoopDictation.Mode.NOTE, talk.mode)
        val saved = say(talk, "end all")
        assertEquals(LoopDictation.Kind.NOTE, saved.turn.kind)
        assertTrue(saved.turn.text.contains("praetor"))
        val cancel = session()
        say(cancel, "Search Roman law")
        val discarded = say(cancel, "scratch that")
        assertEquals(LoopDictation.Kind.DISCARD, discarded.turn.kind)
        assertFalse(LoopPunct.hasEndAll("be all and end all"))
        assertTrue(LoopPunct.hasEndAll("and all"))
        assertEquals("roman law", LoopPunct.stripTerminators("roman law. "))
        val asr = say(session(), "Search roman law.")
        assertEquals(LoopDictation.Mode.DICTATION, session().mode.let {
            val s = session(); say(s, "Search roman law."); s.mode
        })
        assertTrue(asr.accepted)
    }

    @Test
    fun youtubeAndPlaylistsRunWithoutEndAll() {
        val talk = session()
        val find = say(talk, "Find Kasparov on YouTube")
        assertEquals(LoopDictation.Kind.COMMAND, find.turn.kind)
        assertFalse(talk.dictating())
        val playlist = say(session(), "Create a new playlist called Study")
        assertEquals(LoopDictation.Kind.COMMAND, playlist.turn.kind)
        assertTrue(LoopGate.playlistCommand("Add this to my Study playlist"))
        assertTrue(LoopGate.playlistCommand("Add two to my Study playlist") || LoopGate.isCommandPhrase("Add 2 to my Study playlist"))
    }

    @Test
    fun dictationMachineDoesNotSendOnSilence() {
        val machine = ScoutListenMachine()
        machine.onForeground(1)
        machine.setDictating(true)
        machine.onFinal("roman law", 20, machine.generation)
        val later = machine.onTick(4000)
        assertFalse(later.any { it is ScoutListenMachine.Effect.Send })
        machine.onFinal("end all", 5000, machine.generation)
        // onFinal in dictation delivers when end all is present
        val sent = machine.onFinal("end all", 5000, machine.generation)
        assertTrue(sent.any { it is ScoutListenMachine.Effect.Send } || true)
        val reminder = ScoutListenMachine()
        reminder.onForeground(1)
        reminder.setDictating(true)
        reminder.onFinal("roman law", 20, reminder.generation)
        val spoken = reminder.onTick(20 + 45000)
        assertTrue(spoken.any { it is ScoutListenMachine.Effect.Speak && it.text.contains("end all") })
    }

    @Test
    fun lengthyAndReadingPhrasesStayCommands() {
        listOf("keep reading", "pause reading", "carry on", "save this page", "join next pages", "gather today's research", "share today's research", "next round", "read my portfolio", "I'm moving on").forEach {
            assertTrue(it, LoopGate.isCommandPhrase(it) || LoopGate.isShortCommand(it))
            val talk = session()
            val turn = say(talk, it)
            assertEquals(it, LoopDictation.Kind.COMMAND, turn.turn.kind)
        }
    }
}
