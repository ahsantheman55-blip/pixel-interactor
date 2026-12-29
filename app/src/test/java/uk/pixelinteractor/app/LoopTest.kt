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
        assertEquals("chess openings", req.items[1].topic)
        val history = PortalGroups.choose("roman history", news = false, entertainment = false)
        assertTrue(history.query.contains("site:"))
        val long = PortalGroups.choose("a very long mixed query about several unrelated matters today please", news = false, entertainment = false)
        assertFalse(long.query.contains("site:"))
        assertEquals("news", PortalGroups.subjectOf("climate", news = true, entertainment = false))
        assertEquals("sport", PortalGroups.subjectOf("football", news = false, entertainment = true))
    }

    @Test
    fun resultFilteringAndQuotes() {
        assertTrue(PortalGroups.isSearchEngine("https://www.mojeek.com/news"))
        assertTrue(PortalGroups.isSearchEngine("https://www.google.com/"))
        assertFalse(PortalGroups.isSearchEngine("https://en.wikipedia.org/wiki/Roman_law"))
        val ranked = PortalGroups.rank(
            listOf(
                ResearchSearch.Hit("News", "https://www.bbc.co.uk/news/1", "", "bbc"),
                ResearchSearch.Hit("Wiki", "https://en.wikipedia.org/wiki/Chess", "", "wiki")
            ),
            "chess",
            news = false
        )
        assertEquals("Wiki", ranked.first().title)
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
