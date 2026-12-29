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

    @Test
    fun engineOrderAndFallback() {
        assertEquals(listOf("Google", "OpenAlex", "Brave", "Mojeek", "Bing", "DuckDuckGo"), uk.pixelinteractor.app.scout.ScoutEngines.order(null))
        assertEquals(listOf("OpenAlex", "Google", "Brave", "Mojeek", "Bing", "DuckDuckGo"), uk.pixelinteractor.app.scout.ScoutEngines.order("OpenAlex"))
        assertEquals(6, uk.pixelinteractor.app.scout.ScoutEngines.order("Brave").distinct().size)
        assertTrue(uk.pixelinteractor.app.scout.ScoutEngines.shouldFallback(0, false))
        assertTrue(uk.pixelinteractor.app.scout.ScoutEngines.shouldFallback(0, true))
        assertFalse(uk.pixelinteractor.app.scout.ScoutEngines.shouldFallback(3, false))
        assertEquals("OpenAlex", uk.pixelinteractor.app.scout.ScoutEngines.named("search OpenAlex roman law")?.engine)
        assertEquals("OpenAlex", uk.pixelinteractor.app.scout.ScoutEngines.named("search open alex")?.engine)
        assertEquals(null, uk.pixelinteractor.app.scout.ScoutEngines.named("open alex")?.engine)
        assertEquals("OpenAlex", uk.pixelinteractor.app.scout.ScoutEngines.named("search on OpenAlex")?.engine)
        assertEquals("Google", uk.pixelinteractor.app.scout.ScoutEngines.named("search Google")?.engine)
        assertEquals("Brave", uk.pixelinteractor.app.scout.ScoutEngines.named("search Brave")?.engine)
        assertEquals("Mojeek", uk.pixelinteractor.app.scout.ScoutEngines.named("search Mojeek")?.engine)
        assertEquals("Bing", uk.pixelinteractor.app.scout.ScoutEngines.named("search Bing")?.engine)
        assertEquals("DuckDuckGo", uk.pixelinteractor.app.scout.ScoutEngines.named("search DuckDuckGo")?.engine)
        assertEquals("DuckDuckGo", uk.pixelinteractor.app.scout.ScoutEngines.named("search duck duck go")?.engine)
        assertEquals("roman law", uk.pixelinteractor.app.scout.ScoutEngines.stripEngine("search OpenAlex roman law"))
        assertTrue(ScoutGate.acceptsSpoken("search Brave", false))
        assertFalse(ScoutGate.buildQuery("search OpenAlex roman law").keywords.contains("openalex"))
        assertEquals("Searching for jazz.", uk.pixelinteractor.app.scout.ScoutRouter.startSpeech("Google", "jazz", false))
        assertEquals("Searching for jazz.", uk.pixelinteractor.app.scout.ScoutRouter.startSpeech("Google", "jazz", true))
        assertEquals("Searching Brave for jazz.", uk.pixelinteractor.app.scout.ScoutRouter.startSpeech("Brave", "jazz", true))
    }

    @Test
    fun engineSelectionCommands() {
        val router = uk.pixelinteractor.app.scout.ScoutRouter
        assertEquals("Brave", router.engineChoice("pick Brave"))
        assertEquals("Brave", router.engineChoice("choose Brave"))
        assertEquals("OpenAlex", router.engineChoice("select OpenAlex"))
        assertEquals("Mojeek", router.engineChoice("use Mojeek"))
        assertEquals("Bing", router.engineChoice("try Bing"))
        assertEquals("DuckDuckGo", router.engineChoice("switch to duck duck go"))
        assertEquals("Google", router.engineChoice("search Google"))
        assertEquals("Brave", router.engineChoice("search on Brave"))
        assertEquals("OpenAlex", router.engineChoice("search with open alex"))
        assertEquals("Brave", router.engineChoice("command one pick Brave please"))
        assertEquals("Brave", router.engineChoice("number two use Brave for the next search"))
        assertEquals("Brave", router.engineChoice("please try Brave next"))
        assertEquals(null, router.engineChoice("Brave"))
        assertEquals(null, router.engineChoice("open alex"))
        assertTrue(router.parse("use Brave").holdOnly())
        assertTrue(router.parse("search Brave").holdOnly())
        assertFalse(router.parse("use Brave for roman law").holdOnly())
        assertTrue(router.parse("use Brave to find roman law").core.contains("roman"))
        assertTrue(ScoutGate.acceptsSpoken("use Brave", false))
        assertTrue(ScoutGate.acceptsSpoken("pick OpenAlex", false))
        assertEquals(TalkCommands.Kind.CHOOSE, TalkCommands.parse("choose Brave").kind)
        assertEquals("Brave", router.parse("choose Brave").engine)
        assertEquals(TalkCommands.Kind.CHOOSE, TalkCommands.parse("choose blue").kind)
        assertEquals(null, router.parse("choose blue").engine)
    }

    @Test
    fun threeFamilyRouter() {
        val router = uk.pixelinteractor.app.scout.ScoutRouter
        val all = router.parse("research roman law use Brave must include praetor exclude wikipedia context the republic")
        assertEquals("Brave", all.engine)
        assertTrue(all.core.contains("roman"))
        assertTrue(all.core.contains("law"))
        assertFalse(all.core.contains("brave"))
        assertFalse(all.core.contains("praetor"))
        assertFalse(all.core.contains("wikipedia"))
        assertFalse(all.core.contains("republic"))
        assertEquals(listOf("praetor"), all.include)
        assertEquals(listOf("wikipedia"), all.exclude)
        assertTrue(all.context.contains("republic"))
        assertTrue(all.contextKeywords.contains("republic"))
        val quoted = router.parse("search for first quote use Brave unquote")
        assertEquals(null, quoted.engine)
        assertEquals(listOf("use Brave"), quoted.quotes)
        val negative = router.parse("roman law must not include medieval must include praetor")
        assertTrue(negative.exclude.any { it.contains("medieval") })
        assertTrue(negative.include.any { it.contains("praetor") })
        val dated = router.parse("roman law dated 1990")
        assertEquals(1990, dated.dates.from)
        assertEquals(1990, dated.dates.to)
        assertEquals("after:1990 before:1991", router.googleDates(dated.dates))
        assertEquals("publication_year:1990-1990", router.openAlexFilter(dated.dates))
        val range = router.parse("jazz from 1950 to 1960")
        assertEquals(1950, range.dates.from)
        assertEquals(1960, range.dates.to)
        val built = ScoutGate.buildQuery("research roman law context the republic")
        assertTrue(built.subject.contains("roman"))
        assertFalse(built.subject.contains("republic"))
        assertTrue(built.searchText().contains("republic"))
        assertTrue(router.parse("must include praetor").holdOnly())
        assertTrue(router.parse("context the republic").holdOnly())
        assertTrue(ScoutGate.acceptsSpoken("must include praetor", false))
        assertTrue(ScoutGate.acceptsSpoken("context the republic", false))
        val web = router.webEngineQuery("roman law", listOf("wikipedia"), dated.dates, "Google", "roman law")
        assertTrue(web.contains("-wikipedia"))
        assertTrue(web.contains("after:1990"))
        val brave = router.webEngineQuery("roman law", listOf("wikipedia"), dated.dates, "Brave", "roman law")
        assertTrue(brave.contains("1990"))
        assertFalse(brave.contains("after:"))
        val assembled = router.assembleQuery("roman law", emptyList(), listOf("praetor"), "republic")
        assertTrue(assembled.contains("\"praetor\""))
        assertTrue(assembled.endsWith("republic"))
        val rules = uk.pixelinteractor.app.research.RuleBook(java.io.File.createTempFile("rules", ".json"))
        val hits = listOf(
            uk.pixelinteractor.app.talk.ResearchSearch.Hit("Other title", "https://a.example/1", "", "a.example"),
            uk.pixelinteractor.app.talk.ResearchSearch.Hit("Praetor in Rome", "https://b.example/2", "", "b.example")
        )
        val kept = ScoutSearch.filterScout(
            hits,
            uk.pixelinteractor.app.research.CurationEngine.Filters("roman law", mustInclude = listOf("praetor")),
            rules
        )
        assertEquals(2, kept.size)
        assertEquals("Praetor in Rome", kept.first().title)
    }
}
