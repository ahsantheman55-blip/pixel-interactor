package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.scout.LoopClean
import uk.pixelinteractor.app.scout.LoopGate
import uk.pixelinteractor.app.scout.PortalGroups
import uk.pixelinteractor.app.scout.ScoutGate
import uk.pixelinteractor.app.scout.ScoutListenMachine
import uk.pixelinteractor.app.talk.ResearchSearch

class LoopTest {
    @Test
    fun gatingAndOpeners() {
        assertTrue(LoopGate.accepts("search roman law", false, false))
        assertTrue(LoopGate.accepts("curator chess then jazz", false, false))
        assertTrue(LoopGate.accepts("news climate", false, false))
        assertTrue(LoopGate.accepts("entertainment football", false, false))
        assertFalse(LoopGate.accepts("the weather is nice today", false, false))
        assertTrue(LoopGate.accepts("roman law", true, false))
        assertTrue(LoopGate.isShortCommand("stop"))
        assertTrue(LoopGate.isShortCommand("3"))
        assertFalse(LoopGate.accepts("play something random", false, true))
        assertTrue(LoopGate.accepts("pause", false, true))
        assertTrue(LoopGate.accepts("search jazz", false, true))
    }

    @Test
    fun curatorSplitAndPortals() {
        val req = LoopGate.parse("curator roman law then chess openings; jazz history")
        assertEquals(3, req!!.items.size)
        assertEquals("roman law", req.items[0].topic)
        assertTrue(req.items[1].topic.contains("chess openings"))
        val history = PortalGroups.choose("roman history", news = false, entertainment = false)
        assertTrue(history.domains.contains("worldhistory.org"))
        val parsed = LoopGate.parse("search roman history")
        assertFalse(parsed!!.items.first().restricted)
        assertTrue(parsed.items.first().domains.isEmpty())
        val software = PortalGroups.subjectOf("software engineering", news = false, entertainment = false)
        assertEquals("general research", software)
        val long = PortalGroups.choose("a very long mixed query about several unrelated matters today please", news = false, entertainment = false)
        assertFalse(long.restricted)
        assertEquals("news", PortalGroups.subjectOf("climate", news = true, entertainment = false))
        assertEquals("sport", PortalGroups.subjectOf("football", news = false, entertainment = true))
        assertEquals("general research", PortalGroups.subjectOf("jazz piano", news = false, entertainment = true))
        assertTrue(LoopGate.accepts("two", false, false))
        assertTrue(LoopGate.accepts("number two", false, false))
        assertTrue(LoopGate.accepts("links", false, false))
        assertTrue(LoopGate.accepts("headings", false, false))
        assertTrue(LoopGate.accepts("go to wikipedia", false, false))
        assertTrue(LoopGate.accepts("previous", false, false))
        assertTrue(LoopGate.accepts("louder", false, false))
        assertTrue(LoopGate.accepts("try again", false, false))
        assertTrue(LoopGate.accepts("use Mojeek", false, false))
        assertTrue(LoopGate.accepts("Kasparov", false, false, resultsOpen = true))
        assertEquals(null, LoopGate.parse("help", expected = true))
        assertEquals(null, LoopGate.parse("next", expected = true))
        assertEquals("curator", LoopGate.opener("watson curate a roman law then chess"))
        assertEquals("entertainment", LoopGate.opener("entertain football"))
        assertEquals("top news", LoopGate.parse("news")!!.items.first().topic)
        assertEquals("Roman law", LoopGate.exactPhrase("exact phrase Roman law end phrase"))
        assertTrue(LoopGate.accepts("search roman law must include praetor", false, false))
        assertTrue(LoopGate.accepts("must include praetor", false, false))
        assertTrue(LoopGate.accepts("context the republic", false, false))
        assertTrue(LoopGate.accepts("use OpenAlex", false, false))
        assertTrue(LoopGate.accepts("compare roman law", false, false))
        assertTrue(LoopGate.playlistCommand("create a new playlist called Chess"))
        assertTrue(LoopGate.playlistCommand("add this to Study"))
        assertTrue(LoopGate.playlistCommand("list my playlists"))
        assertTrue(LoopGate.playlistCommand("play my Study playlist"))
        assertTrue(LoopGate.playlistCommand("what's in my Study playlist"))
        assertTrue(LoopGate.playlistCommand("remove this from my Study playlist"))
        assertTrue(LoopGate.playlistCommand("add 2 to my Study playlist"))
        assertTrue(LoopGate.accepts("find kasparov on YouTube", false, true))
        assertTrue(LoopGate.accepts("create playlist Chess", false, true))
        val store = uk.pixelinteractor.app.research.PlaylistStore(java.io.File.createTempFile("lists", ".json"))
        store.create("Study")
        store.add("Study", uk.pixelinteractor.app.research.PlaylistStore.Item("Game", "https://www.youtube.com/watch?v=abcdefghijk", "abcdefghijk"))
        assertTrue(store.spokenItems("Study").contains("1. Game"))
        assertTrue(store.remove("Study", "https://www.youtube.com/watch?v=abcdefghijk"))
        assertTrue(store.find("Study")!!.items.isEmpty())
    }

    @Test
    fun resultFilteringAndQuotes() {
        assertTrue(PortalGroups.isSearchEngine("https://www.mojeek.com/news"))
        assertTrue(PortalGroups.isSearchEngine("https://www.google.com/"))
        assertFalse(PortalGroups.isSearchEngine("https://en.wikipedia.org/wiki/Roman_law"))
        val ranked = PortalGroups.rank(
            listOf(
                ResearchSearch.Hit("News", "https://www.bbc.co.uk/news/1", "", "bbc"),
                ResearchSearch.Hit("Lichess", "https://lichess.org/study", "", "lichess")
            ),
            "chess",
            news = false
        )
        assertEquals("Lichess", ranked.first().title)
        assertEquals(listOf("Roman law"), ScoutGate.parseQuotes("first, quote Roman law unquote").quotes)
        assertEquals(listOf("Roman law"), ScoutGate.parseQuotes("quote Roman law unquote").quotes)
        assertEquals(listOf("Kasparov"), ScoutGate.parseQuotes("1st quote Kasparov end of quote").quotes)
        assertTrue(ScoutGate.hasQuoteMarker("quote number one habeas corpus unquote"))
    }

    @Test
    fun cleaningMumblesAndCommands() {
        assertEquals("roman law", LoopClean.clean("um roman roman law"))
        assertTrue(LoopClean.isMumble("um uh"))
        assertEquals("search roman law", LoopClean.pickAlternative(listOf("sarah roman law", "search roman law")))
        val machine = ScoutListenMachine()
        machine.onForeground(1)
        machine.onPartial("um uh", 10, machine.generation)
        val mumbled = machine.onTick(4000)
        assertTrue(mumbled.any { it is ScoutListenMachine.Effect.Speak && it.text.contains("mumble") })
        val stop = ScoutListenMachine()
        stop.onForeground(1)
        val sent = stop.onFinal("stop", 20, stop.generation)
        assertTrue(sent.any { it is ScoutListenMachine.Effect.Send })
    }

    @Test
    fun playlistCommandsAreShort() {
        assertTrue(LoopGate.isShortCommand("add to playlist"))
        assertTrue(LoopGate.isShortCommand("play playlist"))
        assertTrue(LoopGate.isShortCommand("next track"))
        assertTrue(LoopGate.isShortCommand("volume up"))
    }
}
