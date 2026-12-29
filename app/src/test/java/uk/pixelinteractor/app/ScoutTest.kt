package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.scout.ScoutGate
import uk.pixelinteractor.app.scout.ScoutListenMachine
import uk.pixelinteractor.app.scout.ScoutSearch
import uk.pixelinteractor.app.scout.TalkBackCheck
import uk.pixelinteractor.app.talk.TalkCommands

class ScoutTest {
    @Test
    fun commandCaptureFallbacks() {
        assertEquals("click roman law", TalkCommands.scoutFallback("click roman law", pageOpen = false, listOpen = false))
        assertEquals(null, TalkCommands.scoutFallback("click continue", pageOpen = true, listOpen = false))
        assertEquals("type hello into email", TalkCommands.scoutFallback("type hello into email", pageOpen = false, listOpen = false))
        assertEquals("type hello", TalkCommands.scoutFallback("type hello", pageOpen = false, listOpen = false))
        assertEquals("choose blue", TalkCommands.scoutFallback("choose blue", pageOpen = false, listOpen = false))
        assertEquals("select blue from colour", TalkCommands.scoutFallback("select blue from colour", pageOpen = false, listOpen = false))
        assertEquals("set volume slider to 40", TalkCommands.scoutFallback("set volume slider to 40", pageOpen = false, listOpen = false))
        assertEquals("newsletter", TalkCommands.scoutFallback("check newsletter", pageOpen = false, listOpen = false))
        assertEquals("untick newsletter", TalkCommands.scoutFallback("untick newsletter", pageOpen = false, listOpen = false))
        assertEquals("clear email", TalkCommands.scoutFallback("clear email", pageOpen = false, listOpen = false))
        assertEquals("ships", TalkCommands.scoutFallback("search this page for ships", pageOpen = false, listOpen = false))
        assertEquals("increase brightness", TalkCommands.scoutFallback("increase brightness", pageOpen = false, listOpen = false))
        assertEquals("decrease brightness", TalkCommands.scoutFallback("decrease brightness", pageOpen = false, listOpen = false))
        assertEquals("follow user guide", TalkCommands.scoutFallback("follow user guide", pageOpen = false, listOpen = false))
        assertEquals("press continue", TalkCommands.scoutFallback("press continue", pageOpen = false, listOpen = false))
        assertEquals("tap continue", TalkCommands.scoutFallback("tap continue", pageOpen = false, listOpen = false))
        assertEquals("2", TalkCommands.scoutFallback("2", pageOpen = false, listOpen = false))
        assertEquals(null, TalkCommands.scoutFallback("2", pageOpen = true, listOpen = true))
        assertEquals(TalkCommands.Kind.RESEARCH, TalkCommands.parse("deep military strategy").kind)
        assertEquals(TalkCommands.Kind.CLICK, TalkCommands.parse("click continue").kind)
    }

    @Test
    fun gateQuotesAndQueries() {
        assertTrue(ScoutGate.acceptsSpoken("research Roman law", false))
        assertTrue(ScoutGate.acceptsSpoken("what is metaphysics", false))
        assertTrue(ScoutGate.acceptsSpoken("first quote habeas corpus unquote", false))
        assertFalse(ScoutGate.acceptsSpoken("the weather is nice today", false))
        assertTrue(ScoutGate.acceptsSpoken("list battery technology", false))
        assertFalse(ScoutGate.acceptsSpoken("see the list", false))
        assertTrue(ScoutGate.acceptsSpoken("please list battery technology", false))
        assertEquals(listOf("Roman law"), ScoutGate.parseQuotes("first quote quote Roman law unquote").quotes)
        assertEquals(listOf("Roman law"), ScoutGate.parseQuotes("1st quote quote Roman law unquote").quotes)
        assertEquals(listOf("Roman law"), ScoutGate.parseQuotes("first quote \"\"\"Roman law\"\"\" unquote").quotes)
        assertEquals(listOf("Roman law"), ScoutGate.parseQuotes("first quote Roman law unquote").quotes)
        assertTrue(ScoutGate.parseQuotes("first quote quote Roman law unquote in the republic").plain.contains("republic"))
        assertTrue(ScoutGate.acceptsSpoken("anything at all", true))
        val quotes = ScoutGate.parseQuotes("find first quote Roman law unquote and second quote twelve tables unquote")
        assertEquals(listOf("Roman law", "twelve tables"), quotes.quotes)
        val built = ScoutGate.buildQuery("research Roman law in the 1980s")
        assertTrue(built.keywords.contains("roman"))
        assertTrue(built.keywords.contains("law"))
        assertTrue(ScoutGate.buildQuery("search Google for jazz").googleNow)
        assertTrue(ScoutGate.buildQuery("find cricket").hobby)
        assertTrue(ScoutGate.relatedFields("history of war").isNotEmpty())
        assertEquals("topic in favour" to "topic against", ScoutSearch.compareQueries("topic"))
        assertEquals("topic evidence review", ScoutSearch.evaluateQuery("topic"))
        assertTrue(ScoutSearch.braveUrl("jazz").contains("search.brave.com"))
        assertTrue(ScoutSearch.mojeekUrl("jazz").contains("mojeek.com"))
    }

    @Test
    fun listenTurnTakingAndQuotes() {
        val machine = ScoutListenMachine()
        val start = machine.onForeground(1000)
        assertTrue(start.any { it is ScoutListenMachine.Effect.Start })
        val gen = machine.generation
        assertTrue(machine.onReady(1100, gen).any { it is ScoutListenMachine.Effect.Haptic })
        assertTrue(machine.onReady(1200, gen).none { it is ScoutListenMachine.Effect.Haptic })
        val held = machine.onPartial("first quote roman law unquote", 1300, gen)
        assertTrue(held.any { it is ScoutListenMachine.Effect.Later })
        machine.onRms(8f, 1600, gen)
        assertEquals(ScoutListenMachine.Phase.LISTENING, machine.phase)
        machine.onPartial("first quote roman law unquote in the republic", 1700, gen)
        assertTrue(machine.onTick(2000).none { it is ScoutListenMachine.Effect.Send })
        val ended = machine.onTick(4800)
        assertTrue(ended.any { it is ScoutListenMachine.Effect.Send })
        machine.onSpeaking(true, 3000)
        assertFalse(machine.canStart(3100))
        machine.onSpeaking(false, 4000)
        assertFalse(machine.canStart(4300))
        assertTrue(machine.canStart(4700))
        val sleep = ScoutListenMachine()
        sleep.onForeground(1)
        assertTrue(ScoutListenMachine.sleepPhrase("go to sleep Dr Watson"))
        assertTrue(ScoutListenMachine.wakePhrase("wake up Dr. Watson").first)
        assertTrue(ScoutListenMachine.greeting("hello doctor Watson").first)
        assertEquals("", ScoutListenMachine.greeting("hello Dr Watson").second)
        assertEquals("find jazz", ScoutListenMachine.greeting("hi Watson find jazz").second)
        val backoff = ScoutListenMachine()
        backoff.onForeground(1)
        val hard = backoff.onError(true, "network", 10, backoff.generation)
        assertTrue(hard.any { it is ScoutListenMachine.Effect.Speak })
        val again = backoff.onError(true, "network", 20, backoff.generation)
        assertTrue(again.none { it is ScoutListenMachine.Effect.Speak })
        val silent = ScoutListenMachine()
        silent.onForeground(1)
        val reconnect = silent.onError(false, "", 5, silent.generation)
        assertTrue(reconnect.none { it is ScoutListenMachine.Effect.Speak })
    }

    @Test
    fun talkBackSelfCheck() {
        val quiet = List(3) { TalkBackCheck.Period(1f, 0, 0) }
        assertFalse(TalkBackCheck.shouldWarn(quiet, 4f, headphones = false, overlapDetected = false))
        val loud = List(3) { TalkBackCheck.Period(5f, 0, 0) }
        assertTrue(TalkBackCheck.shouldWarn(loud, 4f, headphones = false, overlapDetected = false))
        assertFalse(TalkBackCheck.shouldWarn(loud, 4f, headphones = true, overlapDetected = false))
        assertTrue(TalkBackCheck.shouldWarn(loud, 4f, headphones = true, overlapDetected = true))
        val overlap = List(3) { TalkBackCheck.Period(1f, 1, 0) }
        assertTrue(TalkBackCheck.shouldWarn(overlap, 4f, headphones = false, overlapDetected = true))
        assertFalse(TalkBackCheck.shouldWarn(loud.take(2), 4f, headphones = false, overlapDetected = true))
        val split = TalkBackCheck.splitLevels(listOf(2f to true, 6f to false))
        assertEquals(listOf(2f), split.first)
        assertEquals(listOf(6f), split.second)
    }

    @Test
    fun reviewFixes() {
        val openAlex = uk.pixelinteractor.app.talk.ResearchSearch.Hit("Paper", "https://example.org/p", "Journal", "OpenAlex")
        val kept = ScoutSearch.filterScout(
            listOf(openAlex),
            uk.pixelinteractor.app.research.CurationEngine.Filters("paper"),
            uk.pixelinteractor.app.research.RuleBook(java.io.File.createTempFile("rules", ".json"))
        )
        assertEquals("OpenAlex", kept.single().source)
        val parsed = ScoutSearch.parseOpenAlex(
            """{"results":[{"display_name":"OA","open_access":{"is_oa":true,"oa_url":null},"doi":"null","primary_location":{"landing_page_url":"https://example.org/oa","source":{"display_name":"Nature"}}},{"display_name":"Closed","open_access":{"is_oa":false,"oa_url":null},"primary_location":{"landing_page_url":"https://example.org/closed"}}]}"""
        )
        assertEquals("https://example.org/oa", parsed.first().url)
        assertEquals("Nature", parsed.first().source)
        assertTrue(ScoutSearch.relatedEnough(listOf(openAlex.copy(title = "Roman law")), "roman law best free materials"))
        assertEquals("roman law", ScoutSearch.relevanceQuery("roman law best free roman materials"))
        assertTrue(ScoutGate.buildQuery("what is metaphysics").keywords.contains("metaphysics"))
        assertFalse(ScoutGate.buildQuery("what is metaphysics").keywords.contains("what"))
        assertTrue(ScoutGate.relatedFields("warm lawn").isEmpty())
        assertTrue(ScoutGate.buildQuery("find cricket").hobby)
        assertFalse(ScoutGate.buildQuery("find cricketball").hobby)
        assertEquals(listOf("Kasparov"), ScoutGate.parseQuotes("first quote, quote, Kasparov, unquote.").quotes)
        assertEquals("", ScoutGate.buildQuery("first quote Kasparov unquote").keywords)
        assertEquals("chess", ScoutListenMachine.greeting("hello doctor Watson chess").second)
        assertEquals("chess", ScoutListenMachine.greeting("hey, hello Dr Watson, chess").second)
        assertTrue(ScoutListenMachine.sleepPhrase("ok go to sleep"))
        assertFalse(ScoutListenMachine.matchesLastSpoken("links", "Opened the page. links are ready"))
        val machine = ScoutListenMachine()
        machine.onForeground(1)
        val gen = machine.generation
        machine.onPartial("roman", 10, gen)
        machine.onFinal("roman law", 20, gen)
        machine.onSpeaking(true, 30)
        assertEquals(ScoutListenMachine.Phase.LISTENING, machine.phase)
        val backoff = ScoutListenMachine()
        backoff.onForeground(1)
        backoff.onError(true, "network", 100, backoff.generation)
        assertFalse(backoff.canStart(200))
        assertTrue(backoff.onTick(200).none { it is ScoutListenMachine.Effect.Start })
        val quote = ScoutListenMachine()
        quote.onForeground(1)
        quote.onPartial("first quote kasparov unquote", 10, quote.generation)
        assertEquals(ScoutListenMachine.Phase.QUOTE_WAIT, quote.phase)
        quote.onSpeaking(true, 20)
        assertTrue(quote.phase != ScoutListenMachine.Phase.QUOTE_WAIT)
        assertEquals(TalkCommands.Kind.NEW_SEARCH, TalkCommands.parse("new search roman law").kind)
        assertEquals("roman law", TalkCommands.parse("new search roman law").argument)
        assertTrue(ScoutGate.acceptsSpoken("search Google", false))
    }
}
