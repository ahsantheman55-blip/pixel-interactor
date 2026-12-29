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
        machine.onPartial("first quote roman law unquote", 1300, gen)
        val held = machine.onFinal("first quote roman law unquote", 1400, gen)
        assertTrue(held.any { it is ScoutListenMachine.Effect.Later })
        machine.onRms(3f, 1600, gen)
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
}
