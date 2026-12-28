package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.music.MusicRecommender
import uk.pixelinteractor.app.nav.CommandParser
import uk.pixelinteractor.app.nav.HeardEntry
import uk.pixelinteractor.app.nav.HeardRoute
import uk.pixelinteractor.app.nav.ParsedCommand
import uk.pixelinteractor.app.profile.FieldMatcher
import uk.pixelinteractor.app.research.DayRecall
import uk.pixelinteractor.app.research.HabitGuess
import uk.pixelinteractor.app.research.OffTopic
import uk.pixelinteractor.app.research.OfflineReasoner
import uk.pixelinteractor.app.research.GrokClient
import uk.pixelinteractor.app.research.GrokGate
import uk.pixelinteractor.app.research.GrokPlanParser
import uk.pixelinteractor.app.research.OfflineJudge
import uk.pixelinteractor.app.research.OfflineMind
import uk.pixelinteractor.app.research.RequestTier
import uk.pixelinteractor.app.research.ResearchPhrases
import uk.pixelinteractor.app.store.DayPlan
import uk.pixelinteractor.app.store.LinkNote
import uk.pixelinteractor.app.store.MemoryLimits
import uk.pixelinteractor.app.store.SavedItem
import uk.pixelinteractor.app.store.SavedList
import uk.pixelinteractor.app.store.ShortItem
import uk.pixelinteractor.app.store.SpokenTurn
import uk.pixelinteractor.app.store.StoreCodec
import uk.pixelinteractor.app.store.StoreState
import uk.pixelinteractor.app.store.UnsavedLike
import uk.pixelinteractor.app.youtube.YouTubeLinks

class CommandParserTest {
    @Test
    fun navigationPhrases() {
        assertEquals(ParsedCommand.Kind.BACK_OUT, CommandParser.parse("Back out").kind)
        assertEquals(ParsedCommand.Kind.NEXT_ONE, CommandParser.parse("next one").kind)
        assertEquals(ParsedCommand.Kind.SKIP_THIS, CommandParser.parse("skip this").kind)
        assertEquals(ParsedCommand.Kind.STAY_HERE, CommandParser.parse("stay here").kind)
        assertEquals(ParsedCommand.Kind.READ_AGAIN, CommandParser.parse("read again").kind)
        assertEquals(ParsedCommand.Kind.MARK_IT, CommandParser.parse("mark it").kind)
        assertEquals(ParsedCommand.Kind.TAKE_ME_HOME, CommandParser.parse("take me home").kind)
        assertEquals(ParsedCommand.Kind.GO_TO_SLEEP, CommandParser.parse("go to sleep").kind)
        assertEquals(ParsedCommand.Kind.APP_SWITCHER, CommandParser.parse("app switcher").kind)
        assertEquals(ParsedCommand.Kind.WHATS_THE_PLAN, CommandParser.parse("what's the plan").kind)
        assertEquals(ParsedCommand.Kind.PREVIOUS_TEXT_BOX, CommandParser.parse("please go back to the previous text box").kind)
        assertEquals(ParsedCommand.Kind.STOP_DICTATING, CommandParser.parse("stop dictating").kind)
    }

    @Test
    fun youtubeLimits() {
        assertEquals(ParsedCommand.Kind.YOUTUBE_SEARCH, CommandParser.parse("search youtube for ancient ships").kind)
        assertEquals("ancient ships", CommandParser.parse("search youtube for ancient ships").argument)
        assertEquals(ParsedCommand.Kind.YOUTUBE_REFUSED, CommandParser.parse("open youtube history").kind)
        assertEquals(
            "https://www.youtube.com/results?search_query=deep+time",
            YouTubeLinks.searchUrl("deep time")
        )
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9wgGcQ",
            YouTubeLinks.videoUrl("https://youtu.be/dQw4w9wgGcQ")
        )
        assertEquals(null, YouTubeLinks.playlistUrl("https://www.youtube.com/playlist?list=HL"))
    }

    @Test
    fun secretsAndTerms() {
        assertEquals(true, FieldMatcher.isSecret("Password", false))
        assertEquals(null, FieldMatcher.keyFor("password"))
        assertEquals("email", FieldMatcher.keyFor("Email address"))
        assertEquals(true, FieldMatcher.isAgreement("I agree to the terms"))
        assertEquals(true, FieldMatcher.isTermsYesButton("I agree"))
        assertEquals(false, FieldMatcher.isSubmitButton("I agree"))
        assertEquals(true, FieldMatcher.isSubmitButton("Create account"))
    }

    @Test
    fun phaseTwoPhrases() {
        assertEquals(ParsedCommand.Kind.ACROBAT, CommandParser.parse("acrobat mode").kind)
        assertEquals(ParsedCommand.Kind.SAVE_FAVOURITE, CommandParser.parse("save this as a favourite").kind)
        assertEquals(ParsedCommand.Kind.BOOKMARK_CATEGORY, CommandParser.parse("bookmark this in world food recipes").kind)
        assertEquals("world food recipes", CommandParser.parse("bookmark this in world food recipes").argument)
        assertEquals(ParsedCommand.Kind.SAVE_POSITION, CommandParser.parse("save this position").kind)
        assertEquals(ParsedCommand.Kind.RETURN_POSITION, CommandParser.parse("return to my place").kind)
        assertEquals(ParsedCommand.Kind.APP_TROUBLE, CommandParser.parse("I'm in trouble with an app").kind)
        assertEquals(ParsedCommand.Kind.TAKE_NOTE, CommandParser.parse("take a note").kind)
        assertEquals(ParsedCommand.Kind.YESTERDAY_NOTES, CommandParser.parse("previous day's notes").kind)
        assertEquals(ParsedCommand.Kind.DAY_JOURNAL, CommandParser.parse("day journal").kind)
        assertEquals(ParsedCommand.Kind.DAY_JOURNAL, CommandParser.parse("my journal").kind)
        assertEquals(ParsedCommand.Kind.DAY_JOURNAL, CommandParser.parse("my journey").kind)
        assertEquals(ParsedCommand.Kind.DAY_JOURNAL, CommandParser.parse("read my journal").kind)
        assertEquals(ParsedCommand.Kind.CHOOSE_THIS, CommandParser.parse("choose this one").kind)
        assertEquals(ParsedCommand.Kind.SAVE_WHERE_WE_WERE, CommandParser.parse("save where we were").kind)
        assertEquals(ParsedCommand.Kind.CARRY_ON_RESEARCH, CommandParser.parse("can we carry on with that research").kind)
        assertEquals(ParsedCommand.Kind.LOST_REROUTE, CommandParser.parse("I'm lost").kind)
        assertEquals(ParsedCommand.Kind.LIKE_THIS, CommandParser.parse("I like this").kind)
        assertEquals(ParsedCommand.Kind.UNKNOWN, CommandParser.parse("find a really good accessible introduction to C++").kind)
        assertEquals(ParsedCommand.Kind.SCREEN_READER_REFUSED, CommandParser.parse("full screen reader").kind)
        assertEquals(ParsedCommand.Kind.YOUTUBE_REFUSED, CommandParser.parse("open youtube history").kind)
        assertEquals(ParsedCommand.Kind.ASK_GROK, CommandParser.parse("ring grok").kind)
        assertEquals(ParsedCommand.Kind.ASK_GROK, CommandParser.parse("ring grok about accessible C++").kind)
        assertEquals("about accessible c++", CommandParser.parse("ring grok about accessible C++").argument)
        assertEquals(ParsedCommand.Kind.SKIP_GROK, CommandParser.parse("don't ring Grok").kind)
        assertEquals(ParsedCommand.Kind.SKIP_GROK, CommandParser.parse("don't use Grok").kind)
        assertEquals(ParsedCommand.Kind.UNKNOWN, CommandParser.parse("find a C++ introduction don't ring Grok").kind)
        assertEquals(ParsedCommand.Kind.FOLLOW_PLAN, CommandParser.parse("follow the plan").kind)
        assertEquals(true, GrokGate.refuses("don't ring Grok"))
        assertEquals(true, GrokGate.asksAgain("ring grok about history"))
        assertEquals(ParsedCommand.Kind.UNKNOWN, CommandParser.parse("the earliest interesting pottery found by archaeologists").kind)
        assertEquals(ParsedCommand.Kind.RECALL_LIST, CommandParser.parse("recall the pottery list").kind)
        assertEquals(ParsedCommand.Kind.RECALL_LIST, CommandParser.parse("recalling the pottery list").kind)
        assertEquals(ParsedCommand.Kind.RECALL_DAY, CommandParser.parse("where do things stand").kind)
        assertEquals(ParsedCommand.Kind.RECALL_WEEK, CommandParser.parse("this week").kind)
        assertEquals(ParsedCommand.Kind.RECALL_PROJECT, CommandParser.parse("where does the pottery project stand").kind)
        assertEquals(true, ResearchPhrases.looksLikeResearch("curate a list of varied resources on pottery"))
        assertEquals(ParsedCommand.Kind.MUSIC_RECOMMEND, CommandParser.parse("play a song").kind)
        assertEquals(ParsedCommand.Kind.SHUFFLE_PLAYLIST, CommandParser.parse("shuffle a playlist").kind)
        assertEquals(ParsedCommand.Kind.VOLUME, CommandParser.parse("raise volume").kind)
        assertEquals(ParsedCommand.Kind.ASK_GROK, CommandParser.parse("ask grok to play a song").kind)
        assertEquals(ParsedCommand.Kind.SKIP_GROK, CommandParser.parse("don't ask Grok").kind)
        assertEquals(true, RequestTier.isSimple(ParsedCommand.Kind.YOUTUBE_SEARCH, "search youtube for bach"))
        assertEquals(false, RequestTier.shouldRingGrok(ParsedCommand.Kind.YOUTUBE_SEARCH, "search youtube for bach", skip = false, force = false))
        assertEquals(false, RequestTier.shouldRingGrok(ParsedCommand.Kind.RESEARCH, "pottery across museums and youtube", skip = false, force = false))
        assertEquals(ParsedCommand.Kind.CONTINUOUS_MODE, CommandParser.parse("continuous mode").kind)
        assertEquals(ParsedCommand.Kind.CONTINUOUS_MODE, CommandParser.parse("quiet mode").kind)
        assertEquals(ParsedCommand.Kind.TAKE_NOTE, CommandParser.parse("take a note here").kind)
        assertEquals("here", CommandParser.parse("take a note here").argument)
        assertEquals(ParsedCommand.Kind.LOOP_DONE, CommandParser.parse("done").kind)
        assertEquals(ParsedCommand.Kind.MAKE_PLAN, CommandParser.parse("make a plan").kind)
        val combined = uk.pixelinteractor.app.nav.CombinedAsk.parse("take a note here and deep research D-Day Air Force")
        assertTrue(combined != null && combined.note && combined.deep)
        val lanes = uk.pixelinteractor.app.research.CuratedLanes.spoken(
            listOf(
                ShortItem("D-Day documentary", "YouTube film", "https://www.youtube.com/watch?v=abcdefghijk", "youtube"),
                ShortItem("JSTOR D-Day", "Scholarly archive", "https://www.jstor.org/", "academic")
            )
        )
        assertTrue(lanes.contains("curated list"))
        assertTrue(lanes.contains("Where do you want to go"))
        assertEquals("documentaries", uk.pixelinteractor.app.research.CuratedLanes.detectLane("stick with YouTube"))
        assertEquals(ParsedCommand.Kind.INTERACTIVE_MODE, CommandParser.parse("interactive mode").kind)
        assertEquals(ParsedCommand.Kind.SMALL_BREAK, CommandParser.parse("I deserve a small break").kind)
        assertEquals(ParsedCommand.Kind.SITE_FEEDBACK, CommandParser.parse("this website was really good").kind)
        assertEquals(ParsedCommand.Kind.TALKBACK_BACK, CommandParser.parse("TalkBack is back on").kind)
        assertEquals(ParsedCommand.Kind.NEW_CONTACT, CommandParser.parse("create a new contact").kind)
        assertEquals(ParsedCommand.Kind.CONFIRM_ADVICE, CommandParser.parse("open it").kind)
        val advice = uk.pixelinteractor.app.research.ResearchAdvisor.advise(
            "pottery",
            listOf(
                ShortItem("JSTOR pottery", "Scholarly archive", "https://www.jstor.org/", "academic"),
                ShortItem("A casual video", "General clip", "https://www.youtube.com/watch?v=abcdefghijk", "youtube")
            ),
            emptyList()
        )
        assertTrue(advice.spoken.contains("compared"))
        assertTrue(advice.spoken.contains("will not open"))
        assertTrue(advice.spoken.contains("Grade"))
        assertTrue(uk.pixelinteractor.app.research.SourceDirectories.all().all { it.url.startsWith("https://") })
        assertTrue(uk.pixelinteractor.app.chess.ChessDiagram.findFen("board rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w") != null)
        assertTrue(uk.pixelinteractor.app.nav.PhoneAdvisor.advise("open the app switcher", "This looks like Settings.", listOf("Wi-Fi")).contains("Say yes"))
        assertTrue(uk.pixelinteractor.app.nav.ModeGate.acting(ParsedCommand.Kind.APP_SWITCHER))
        assertTrue(uk.pixelinteractor.app.reading.DocumentReader.map("Long page", "Opening paragraph with enough words to count as a part.\nAnother paragraph with enough words to count as a part.").contains("Document map"))
        assertEquals(false, RequestTier.shouldRingGrok(ParsedCommand.Kind.RESEARCH, "pottery don't ask grok", skip = false, force = false))
        assertEquals(true, RequestTier.shouldRingGrok(ParsedCommand.Kind.YOUTUBE_SEARCH, "ask grok to play bach", skip = false, force = true))
        assertEquals(ParsedCommand.Kind.DAY_TRACK, CommandParser.parse("day track").kind)
        assertEquals(ParsedCommand.Kind.HABITS, CommandParser.parse("phone habits").kind)
        assertEquals(ParsedCommand.Kind.LOCAL_RECOMMEND, CommandParser.parse("recommend something").kind)
    }

    @Test
    fun storeAndJudge() {
        val encoded = StoreCodec.encode(
            StoreState(
                items = listOf(SavedItem("1", "favourite", "LearnCpp", "https://www.learncpp.com/", "", "study")),
                unsavedLike = UnsavedLike("a video")
            )
        )
        val decoded = StoreCodec.decode(encoded)
        assertEquals("LearnCpp", decoded.items.first().title)
        assertEquals("a video", decoded.unsavedLike?.title)
        val eventDecoded = StoreCodec.decode(
            StoreCodec.encode(
                StoreState(
                    events = listOf(
                        uk.pixelinteractor.app.store.AppEvent("2026-12-27", "launch", "Watson opened from the launcher")
                    )
                )
            )
        )
        assertEquals("launch", eventDecoded.events.first().kind)
        assertTrue(eventDecoded.events.first().text.contains("launcher"))
        val planEncoded = StoreCodec.encode(
            StoreState(
                dayPlan = DayPlan(
                    day = "2026-12-27",
                    request = "C++",
                    nudge = "Start with a text tutorial.",
                    discipline = "programming",
                    criteria = "accessible C++",
                    items = listOf(ShortItem("LearnCpp", "Text first", "https://www.learncpp.com/", "grok")),
                    instructions = listOf("Open https://www.learncpp.com/")
                )
            )
        )
        val planDecoded = StoreCodec.decode(planEncoded)
        assertEquals("Start with a text tutorial.", planDecoded.dayPlan?.nudge)
        assertEquals("LearnCpp", planDecoded.dayPlan?.items?.first()?.title)
        val parsed = GrokPlanParser.parse(
            """{"nudge":"Use a text course.","discipline":"programming","criteria":"C++","items":[{"title":"LearnCpp","summary":"Clear headings","url":"https://www.learncpp.com/"}],"steps":["Open the tutorial"],"instructions":["Open https://www.learncpp.com/"]}""",
            "C++",
            "2026-12-27"
        )
        assertEquals("Use a text course.", parsed.nudge)
        assertEquals("LearnCpp", parsed.items.first().title)
        assertEquals("Open https://www.learncpp.com/", parsed.instructions.first())
        val many = (1..15).joinToString(",") { """{"title":"Item $it","summary":"S$it","url":""}""" }
        val big = GrokPlanParser.parse("""{"nudge":"Many items.","items":[$many]}""", "pottery", "2026-12-27")
        assertEquals(15, big.items.size)
        val memory = StoreCodec.decode(
            StoreCodec.encode(
                StoreState(
                    lists = listOf(
                        SavedList(
                            "1",
                            "earliest interesting pottery",
                            listOf(LinkNote("British Museum", "https://www.britishmuseum.org/", "institution"))
                        )
                    ),
                    turns = listOf(SpokenTurn("2026-12-20", "heard", "pottery research")),
                    dayPlan = DayPlan(
                        day = "2026-12-20",
                        request = "pottery",
                        nudge = "Start with museum pages.",
                        discipline = "pottery",
                        criteria = "earliest pottery"
                    ),
                    plans = listOf(
                        DayPlan(
                            day = "2026-12-20",
                            request = "pottery",
                            nudge = "Start with museum pages.",
                            discipline = "pottery",
                            criteria = "earliest pottery"
                        )
                    )
                )
            )
        )
        assertEquals("earliest interesting pottery", memory.lists.first().title)
        assertEquals("Start with museum pages.", memory.dayPlan?.nudge)
        assertTrue(DayRecall.project(memory, "pottery").contains("pottery"))
        assertTrue(DayRecall.offlineAnswer(memory, "2026-12-27", "pottery").contains("Offline fallback"))
        assertEquals(400, MemoryLimits.LISTS)
        assertEquals(8000, MemoryLimits.TURNS)
        val mind = StoreState(
            enjoyments = listOf(uk.pixelinteractor.app.store.Enjoyment("2026-12-27", "Bach", true)),
            habits = listOf(uk.pixelinteractor.app.store.AppHabit("youtube", 6, "2026-12-27", "search")),
            lastApp = "youtube"
        )
        assertTrue(OfflineMind.enjoyment(mind).contains("Bach"))
        assertTrue(OfflineMind.habits(mind).contains("youtube"))
        assertTrue(OfflineMind.recommend(mind).contains("Local recommendation"))
        assertTrue(OfflineMind.dayTrack(mind, "2026-12-27").contains("Day track"))
        val deep = StoreState(
            habits = listOf(uk.pixelinteractor.app.store.AppHabit("com.bank.app", 9, "2026-12-20", "opened")),
            enjoyments = listOf(uk.pixelinteractor.app.store.Enjoyment("2026-12-21", "com.bank.app", false)),
            notes = listOf(uk.pixelinteractor.app.store.VoiceNote("n1", "2026-12-21", "bank app felt hard and inaccessible")),
            dailyRules = "keep today simple"
        )
        val guesses = HabitGuess.guesses(deep, "2026-12-27")
        assertTrue(guesses.isNotEmpty())
        assertTrue(guesses.first().note.contains("Deeper guess"))
        assertTrue(guesses.first().evidence.isNotEmpty())
        val planState = StoreState(
            dayPlan = DayPlan("2026-12-27", "pottery", "Start with museums.", "pottery", "earliest pottery")
        )
        assertEquals(true, OffTopic.isOffTopic(planState, "tell me a joke about the weather today please"))
        val answer = OfflineReasoner.converse(planState, "2026-12-27", "where does the pottery work stand")
        assertTrue(answer.contains("held plan") || answer.contains("pottery") || answer.contains("local answer") || answer.contains("no stored"))
        assertTrue(!answer.contains("I am using local reasoning"))
        assertTrue(answer.contains("event log"))
        assertTrue(answer.contains("journal"))
        assertTrue(answer.contains("answer") || answer.contains("still need") || answer.contains("Next") || answer.contains("held plan"))
        val emptyThink = OfflineReasoner.think(StoreState(), "2026-12-27", "pottery", "No Grok key is stored, so I cannot ring Grok.")
        assertTrue(emptyThink.contains("No Grok key"))
        assertTrue(emptyThink.contains("no deliberate journal"))
        assertTrue(!emptyThink.contains("I still need no"))
        assertTrue(emptyThink.contains("look up a first website"))
        val journalState = StoreState(
            journal = listOf(
                uk.pixelinteractor.app.store.JournalEntry("2026-12-27", "heard", "find the first website"),
                uk.pixelinteractor.app.store.JournalEntry("2026-12-27", "app", "com.android.chrome"),
                uk.pixelinteractor.app.store.JournalEntry("2026-12-27", "note", "pottery notes")
            )
        )
        val heardThink = OfflineReasoner.think(journalState, "2026-12-27", "pottery", "No Grok key is stored, so I cannot ring Grok.")
        assertTrue(heardThink.contains("pottery notes"))
        assertTrue(!heardThink.contains("find the first website"))
        assertTrue(!heardThink.contains("com.android.chrome"))
        val spokenJournal = uk.pixelinteractor.app.research.JournalSpeak.speak(journalState, "2026-12-27")
        assertTrue(spokenJournal.contains("pottery notes"))
        assertTrue(!spokenJournal.contains("com.android.chrome"))
        assertTrue(!spokenJournal.contains("find the first website"))
        assertTrue(OfflineReasoner.widerPlan(planState, "2026-12-27", "phone").contains("Next step"))
        val list = OfflineJudge.shortlist(
            "accessible introduction to C++",
            decoded.items,
            8
        )
        assertTrue(list.isNotEmpty())
        assertTrue(list.isNotEmpty())
        assertTrue(list.any { it.title.contains("C++", true) || it.title.contains("LearnCpp") || it.summary.contains("C++") })
    }

    @Test
    fun musicAndGrokWithoutKey() {
        val taught = MusicRecommender.teachLike(uk.pixelinteractor.app.store.MusicTaste(), "calm")
        val pieces = MusicRecommender.recommend("calm baroque", taught)
        assertTrue(pieces.isNotEmpty())
        val reply = GrokClient.ask("", "rank these notes")
        assertEquals(false, reply.ok)
        assertTrue(reply.error.contains("No Grok key"))
        assertEquals("grok-4.7", GrokClient.MODEL)
        assertEquals(ParsedCommand.Kind.STUDY, CommandParser.parse("I want to study something").kind)
        assertEquals(ParsedCommand.Kind.STUDY, CommandParser.parse("study earliest pottery").kind)
        assertEquals(ParsedCommand.Kind.MOVE_ON, CommandParser.parse("move on").kind)
        assertEquals(ParsedCommand.Kind.ITINERARY, CommandParser.parse("what's this itinerary of today").kind)
        assertEquals(ParsedCommand.Kind.CHESS, CommandParser.parse("find test games where Black won").kind)
        val games = uk.pixelinteractor.app.chess.ChessLibrary.starter
        assertTrue(games.size >= 2)
        assertTrue(games.first().moves.isNotEmpty())
        val ranked = uk.pixelinteractor.app.chess.ChessJudge.rank(games, wantBlackWin = true, wantLong = false, wantOpposite = false)
        assertTrue(ranked.isNotEmpty())
        val board = uk.pixelinteractor.app.chess.ChessBoard()
        assertEquals(true, board.applySan("e4"))
        assertTrue(uk.pixelinteractor.app.reading.ReadingCore.judgeMinutes("short") in 1..5)
        assertEquals(5000, MemoryLimits.ITEMS)
        assertEquals(4000, MemoryLimits.YOUTUBE)
        val planReply = GrokClient.askPlan("", "rank these notes", "2026-12-27")
        assertEquals(false, planReply.first.ok)
        assertEquals(null, planReply.second)
    }

    @Test
    fun watson070ReadingAndBrief() {
        val html = """
            <html><head><title>Pottery</title><style>.x{}</style><script>alert(1)</script></head>
            <body>
              <nav>Home About Contact</nav>
              <header>Site header</header>
              <div class="cookie-banner">Accept cookies</div>
              <article>
                <h1>Early pottery</h1>
                <p>The earliest pottery was made by firing clay vessels for storing food.</p>
                <p>Archaeologists compare sherds from several sites before dating a find.</p>
              </article>
              <footer>Footer links</footer>
              <aside class="sidebar">Sidebar junk</aside>
            </body></html>
        """.trimIndent()
        val article = uk.pixelinteractor.app.net.HtmlDeclutter.extract(html, "https://example.org/pottery")
        assertTrue(article.ok)
        assertTrue(article.text.contains("earliest pottery"))
        assertTrue(!article.text.contains("Accept cookies"))
        assertTrue(!article.text.contains("Sidebar junk"))
        assertTrue(!article.text.contains("alert"))
        assertTrue(!article.text.contains("Home About Contact"))
        val blocked = uk.pixelinteractor.app.net.HtmlDeclutter.extract(
            "<html><body>Unfortunately, bots use DuckDuckGo too. anomaly-modal</body></html>"
        )
        assertTrue(!blocked.ok)
        assertTrue(blocked.reason.contains("DuckDuckGo"))
        val groups = uk.pixelinteractor.app.research.ResearchBrief.group(
            listOf(
                ShortItem("JSTOR pottery", "Scholarly", "https://www.jstor.org/", "academic"),
                ShortItem("A podcast", "History podcast", "https://example.org/show.mp3", "audio"),
                ShortItem("A film", "YouTube", "https://www.youtube.com/watch?v=abcdefghijk", "youtube")
            )
        )
        assertEquals(1, groups.websites.size)
        assertEquals(1, groups.audio.size)
        assertEquals(1, groups.video.size)
        val brief = uk.pixelinteractor.app.research.ResearchBrief.spoken("pottery", groups.websites + groups.audio + groups.video)
        assertTrue(brief.contains("Websites"))
        assertTrue(brief.contains("Audio"))
        assertTrue(brief.contains("Video"))
        val answer = uk.pixelinteractor.app.research.ResearchBrief.answer(
            "What was the earliest pottery used for?",
            brief,
            listOf(article.text)
        )
        assertTrue(answer.contains("storing food") || answer.contains("pottery"))
        assertEquals(
            uk.pixelinteractor.app.reading.HandsFreeReading.Action.CONTINUE,
            uk.pixelinteractor.app.reading.HandsFreeReading.actionFor("keep reading")
        )
        assertTrue(uk.pixelinteractor.app.reading.HandsFreeReading.wantsRead("read the first one"))
        assertTrue(uk.pixelinteractor.app.reading.HandsFreeReading.wantsScreenRead("read this page"))
        assertEquals(ParsedCommand.Kind.READ_SCREEN, CommandParser.parse("read this page").kind)
        val long = (1..80).joinToString(" ") { "This is sentence number $it about pottery and firing clay." }
        assertTrue(long.length > 1400)
        val chunks = uk.pixelinteractor.app.speech.SpeechChunks.split(long)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 420 })
        assertEquals(long.replace(Regex("\\s+"), " ").trim(), chunks.joinToString(" "))
        val phaseTwoFile = listOf(
            java.io.File("src/main/java/uk/pixelinteractor/app/nav/PhaseTwo.kt"),
            java.io.File("app/src/main/java/uk/pixelinteractor/app/nav/PhaseTwo.kt")
        ).first { it.exists() }
        val phaseTwo = phaseTwoFile.readText()
        assertTrue(phaseTwo.contains("openAndReadFirst("))
        assertTrue(phaseTwo.contains("beginHandsFree"))
        assertTrue(phaseTwo.contains("research-brief"))
        assertTrue(!phaseTwo.contains("openUrl(item.url, \"Taking you to"))
    }

    @Test
    fun watson080MultiAiLoop() {
        assertEquals(ParsedCommand.Kind.MULTI_AI_START, CommandParser.parse("start multi-AI research on D-Day").kind)
        assertEquals(ParsedCommand.Kind.MULTI_AI_START, CommandParser.parse("ask the AIs about pottery").kind)
        assertEquals(ParsedCommand.Kind.MULTI_AI_CONFIG, CommandParser.parse("use Claude, ChatGPT, and Grok").kind)
        assertEquals(ParsedCommand.Kind.MULTI_AI_CONFIG, CommandParser.parse("skip Perplexity").kind)
        assertEquals(ParsedCommand.Kind.MULTI_AI_CAPTURE, CommandParser.parse("capture").kind)
        assertEquals(ParsedCommand.Kind.MULTI_AI_COMPARE, CommandParser.parse("compare them").kind)
        assertEquals(ParsedCommand.Kind.MULTI_AI_SHUFFLE, CommandParser.parse("shuffle answers").kind)
        val chosen = uk.pixelinteractor.app.research.AiShortlist.customise(
            uk.pixelinteractor.app.research.AiShortlist.defaults,
            "use Claude, ChatGPT, and Grok"
        )
        assertEquals(3, chosen.size)
        val skipped = uk.pixelinteractor.app.research.AiShortlist.customise(
            uk.pixelinteractor.app.research.AiShortlist.defaults,
            "skip Perplexity"
        )
        assertEquals(4, skipped.size)
        assertTrue(skipped.none { it.name == "Perplexity" })
        val loop = uk.pixelinteractor.app.research.MultiAiLoop()
        val started = loop.start("D-Day air force", chosen)
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.INTERVIEW, loop.stage)
        assertTrue(started.contains("First question"))
        loop.answerInterview("What did each air force do?")
        val confirm = loop.answerInterview("All sides, 1944.")
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.CONFIRM, loop.stage)
        assertTrue(confirm.contains("shaped"))
        val prompt = loop.confirmPrompt()
        assertTrue(prompt.contains("D-Day"))
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.HANDOFF, loop.stage)
        val handoff = loop.handedOff()
        assertTrue(handoff.contains("Focus is on the input box"))
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.AWAIT_CAPTURE, loop.stage)
        loop.capture("ChatGPT says the Allied air forces supported the landings.")
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.SUMMARISE, loop.stage)
        loop.summarised("Allied air support mattered.")
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.HANDOFF, loop.stage)
        val blocked = uk.pixelinteractor.app.research.LocalBrain.summariseOne("Claude", "A long reply about radar and night fighters.")
        assertTrue(blocked.contains("Claude"))
        val compare = uk.pixelinteractor.app.research.NanoFallback.localCompare(
            mapOf("ChatGPT" to "Allied air support mattered.", "Claude" to "Radar and night fighters mattered.")
        )
        assertTrue(compare.contains("ChatGPT"))
        assertTrue(compare.contains("Claude"))
        loop.capture("Claude mentions radar.")
        loop.summarised("Radar mattered.")
        loop.capture("Grok mentions weather.")
        loop.summarised("Weather mattered.")
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.COMPARE, loop.stage)
        assertTrue(loop.shuffle().contains(":") || loop.whatDid("Claude").contains("Claude"))
        assertTrue(loop.whatDid("Claude").contains("Radar") || loop.whatDid("Claude").contains("radar"))
        val sites = uk.pixelinteractor.app.research.AiShortlist.defaults
        assertEquals(
            uk.pixelinteractor.app.research.AiBrowserRoute.Mode.EMBEDDED,
            uk.pixelinteractor.app.research.AiBrowserRoute.modeFor(sites.first { it.name == "ChatGPT" })
        )
        assertEquals(
            uk.pixelinteractor.app.research.AiBrowserRoute.Mode.EMBEDDED,
            uk.pixelinteractor.app.research.AiBrowserRoute.modeFor(sites.first { it.name == "Claude" })
        )
        assertEquals(
            uk.pixelinteractor.app.research.AiBrowserRoute.Mode.EMBEDDED,
            uk.pixelinteractor.app.research.AiBrowserRoute.modeFor(sites.first { it.name == "Grok" })
        )
        assertEquals(
            uk.pixelinteractor.app.research.AiBrowserRoute.Mode.EMBEDDED,
            uk.pixelinteractor.app.research.AiBrowserRoute.modeFor(sites.first { it.name == "Perplexity" })
        )
        assertEquals(
            uk.pixelinteractor.app.research.AiBrowserRoute.Mode.CHROME,
            uk.pixelinteractor.app.research.AiBrowserRoute.modeFor(sites.first { it.name == "Gemini" })
        )
        assertEquals(
            uk.pixelinteractor.app.research.AiBrowserRoute.Mode.CHROME,
            uk.pixelinteractor.app.research.AiBrowserRoute.modeFor(
                uk.pixelinteractor.app.research.AiShortlist.Site("YouTube", "https://www.youtube.com", listOf("youtube"))
            )
        )
        assertEquals(
            uk.pixelinteractor.app.research.AiBrowserRoute.Mode.CHROME,
            uk.pixelinteractor.app.research.AiBrowserRoute.modeFor(sites.first { it.name == "ChatGPT" }, forceChrome = true)
        )
        assertTrue(uk.pixelinteractor.app.research.AiBrowserRoute.looksBlocked("Error 403: disallowed_useragent"))
        val captured = "Claude says the landings needed air cover and radar warning through the night."
        val foreground = uk.pixelinteractor.app.research.LocalBrain.summariseOne("Claude", captured)
        assertTrue(foreground.isNotBlank())
        val quota = uk.pixelinteractor.app.research.NanoFallback.localSummary("Claude", captured)
        assertTrue(quota.contains("Claude"))
    }

    @Test
    fun watson081SpeechErrors() {
        val silence = uk.pixelinteractor.app.speech.SpeechErrors
        assertTrue(silence.isSilence(android.speech.SpeechRecognizer.ERROR_NO_MATCH))
        assertTrue(silence.isSilence(android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(!silence.isSilence(android.speech.SpeechRecognizer.ERROR_CLIENT))
        assertTrue(!silence.needsRecreate(android.speech.SpeechRecognizer.ERROR_NO_MATCH))
        assertTrue(silence.needsRecreate(android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertTrue(silence.needsRecreate(android.speech.SpeechRecognizer.ERROR_AUDIO))
        assertTrue(silence.needsRecreate(android.speech.SpeechRecognizer.ERROR_SERVER_DISCONNECTED))
        assertTrue(silence.shouldFallbackFromOnDevice(android.speech.SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED))
        assertTrue(silence.shouldFallbackFromOnDevice(android.speech.SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE))
        assertTrue(silence.shouldFallbackFromOnDevice(android.speech.SpeechRecognizer.ERROR_CLIENT))
        assertTrue(!silence.shouldFallbackFromOnDevice(android.speech.SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals("recognizer busy", silence.humanName(android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertEquals("permission denied", silence.humanName(android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertEquals("language unavailable", silence.humanName(android.speech.SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE))
    }

    @Test
    fun watson082WorkLoopAndLists() {
        val loop = uk.pixelinteractor.app.research.MultiAiLoop()
        loop.start("pottery", uk.pixelinteractor.app.research.AiShortlist.defaults.take(3))
        loop.answerInterview("How was it fired?")
        loop.answerInterview("British museums.")
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.CONFIRM, loop.stage)
        loop.setShapedPrompt("How was British museum pottery fired?")
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.CONFIRM, loop.stage)
        assertEquals("How was British museum pottery fired?", loop.shapedPrompt)
        loop.confirmPrompt()
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.HANDOFF, loop.stage)
        loop.reset()
        assertEquals(uk.pixelinteractor.app.research.MultiAiLoop.Stage.IDLE, loop.stage)

        val route = uk.pixelinteractor.app.research.AiBrowserRoute
        assertTrue(route.looksBlocked("Please verify you are human"))
        assertTrue(route.looksBlocked("Just a moment... checking your browser"))
        assertTrue(route.looksBlocked("https://challenges.cloudflare.com/cdn-cgi/challenge"))
        assertTrue(route.looksBlocked("https://accounts.google.com/v3/signin/identifier"))
        assertTrue(route.looksBlocked("https://accounts.google.com/o/oauth2/auth"))
        assertTrue(route.looksBlocked("Error 403: disallowed_useragent"))

        val items = listOf(
            ShortItem("Alpha site", "Web", "https://example.org/a", "web"),
            ShortItem("Beta site", "Web", "https://example.org/b", "web"),
            ShortItem("Gamma site", "Web", "https://example.org/c", "web"),
            ShortItem("Delta site", "Web", "https://example.org/d", "web"),
            ShortItem("Epsilon site", "Web", "https://example.org/e", "web"),
            ShortItem("A podcast", "History podcast", "https://example.org/show.mp3", "audio"),
            ShortItem("A film", "YouTube", "https://www.youtube.com/watch?v=abcdefghijk", "youtube")
        )
        val first = uk.pixelinteractor.app.research.ResearchBrief.spoken("pottery", items)
        assertTrue(first.contains("more websites") || first.contains("read all"))
        val page = uk.pixelinteractor.app.research.ResearchBrief.page(items, "websites", 4)
        assertTrue(page.first.contains("Epsilon site"))
        assertEquals(5, page.second)
        val kept = mutableSetOf<Int>()
        val afterKeep = uk.pixelinteractor.app.research.ResearchBrief.applyListCommand(items, "keep item 2", kept)!!
        assertTrue(kept.contains(2))
        val afterDrop = uk.pixelinteractor.app.research.ResearchBrief.applyListCommand(afterKeep.first, "drop item 1", kept)!!
        assertTrue(afterDrop.first.none { it.title == "Alpha site" })
        val sorted = uk.pixelinteractor.app.research.ResearchBrief.applyListCommand(afterDrop.first, "sort by title", kept)!!
        assertEquals(sorted.first.map { it.title }.sortedBy { it.lowercase() }, sorted.first.map { it.title })
        val onlyWeb = uk.pixelinteractor.app.research.ResearchBrief.applyListCommand(items, "only websites", kept)!!
        assertTrue(onlyWeb.first.all { !it.url.contains("youtube") && !it.url.contains(".mp3") })
        val readKept = uk.pixelinteractor.app.research.ResearchBrief.applyListCommand(items, "read kept items", kept)!!
        assertTrue(readKept.second.contains("Beta site") || readKept.first.isNotEmpty())
        assertTrue(uk.pixelinteractor.app.research.ResearchBrief.readAll(items).contains("Epsilon site"))

        val collected = uk.pixelinteractor.app.research.ResearchBrief.spoken("pottery", items)
        assertTrue(collected.contains("Research brief"))
        val tail = "OLD START " + "x".repeat(3200) + " NEW ANSWER AT THE END."
        val summary = uk.pixelinteractor.app.research.NanoFallback.localSummary("Claude", tail)
        assertTrue(summary.contains("NEW ANSWER") || summary.contains("Claude"))
    }

    @Test
    fun watson083NanoConversation() {
        val natural = "I have been thinking about the museum visit and go on Wikipedia later, what should I ask first?"
        val parsed = CommandParser.parse(natural)
        assertEquals(ParsedCommand.Kind.WIKI_LOOKUP, parsed.kind)
        assertEquals(ParsedCommand.Kind.WIKI_LOOKUP, CommandParser.parse("go on wikipedia").kind)
        assertEquals(ParsedCommand.Kind.WIKI_LOOKUP, CommandParser.parse("go to wikipedia").kind)
        assertEquals(ParsedCommand.Kind.WIKI_LOOKUP, CommandParser.parse("open wikipedia").kind)
        assertEquals("wikipedia", uk.pixelinteractor.app.research.NamedSites.match("go on wikipedia")?.name)
        assertEquals(ParsedCommand.Kind.SOURCE_DIRECTORY, CommandParser.parse("source directories").kind)
        assertEquals(ParsedCommand.Kind.SOURCE_DIRECTORY, CommandParser.parse("directory search").kind)
        assertEquals(ParsedCommand.Kind.GO_TO_SLEEP, CommandParser.parse("go to sleep").kind)
        assertEquals(ParsedCommand.Kind.RESEARCH, CommandParser.parse("research pottery").kind)
        val advice = uk.pixelinteractor.app.research.ResearchAdvisor.advise(
            "wikipedia pottery",
            listOf(ShortItem("A page", "Found on the web.", "https://example.org/pottery", "web")),
            emptyList()
        )
        assertTrue(!advice.spoken.contains("directories"))
    }

    @Test
    fun watson084WikiYoutubeReturn() {
        assertEquals("saladin", uk.pixelinteractor.app.research.WikipediaReader.extractTopic("go on wikipedia about saladin"))
        assertEquals("roman pottery", uk.pixelinteractor.app.research.WikipediaReader.extractTopic("look up roman pottery on wikipedia"))
        assertEquals("saladin", CommandParser.parse("go on wikipedia about saladin").argument)
        assertEquals(ParsedCommand.Kind.WIKI_LOOKUP, CommandParser.parse("search wikipedia for saladin").kind)
        assertEquals(ParsedCommand.Kind.WIKI_LOOKUP, CommandParser.parse("read about saladin on wikipedia").kind)
        assertEquals(ParsedCommand.Kind.RETURN_ARTICLE, CommandParser.parse("back to the article").kind)
        assertEquals(ParsedCommand.Kind.YOUTUBE_LECTURE, CommandParser.parse("find a lecture on youtube").kind)
        assertEquals(ParsedCommand.Kind.READ_MORE, CommandParser.parse("read more").kind)

        val article = uk.pixelinteractor.app.research.WikipediaReader.Article(
            title = "Saladin",
            url = "https://en.wikipedia.org/wiki/Saladin",
            summary = "Saladin was a sultan.",
            sections = listOf("Opening section about Saladin and his rise.", "Later section about the crusades and Jerusalem.")
        )
        uk.pixelinteractor.app.research.SessionHandoff.saveArticle(article, 1)
        val handed = uk.pixelinteractor.app.research.SessionHandoff.markYoutubeHandoff()
        assertEquals("Saladin", handed.title)
        assertEquals(1, handed.index)
        assertTrue(handed.returnSaved)
        val restored = uk.pixelinteractor.app.research.SessionHandoff.restore()
        assertEquals("Saladin", restored.title)
        assertEquals(1, restored.index)
        assertEquals("Later section about the crusades and Jerusalem.", restored.currentSection())
        val encoded = uk.pixelinteractor.app.research.SessionHandoff.encode()
        uk.pixelinteractor.app.research.SessionHandoff.load("")
        uk.pixelinteractor.app.research.SessionHandoff.load(encoded)
        assertEquals("Saladin", uk.pixelinteractor.app.research.SessionHandoff.current.title)
        assertEquals(1, uk.pixelinteractor.app.research.SessionHandoff.current.index)

        assertEquals(
            "Saladin university lecture",
            uk.pixelinteractor.app.research.SessionHandoff.youtubeQuery("")
        )
        assertEquals(
            "roman pottery lecture",
            uk.pixelinteractor.app.research.SessionHandoff.youtubeQuery("roman pottery lecture")
        )

        assertEquals(
            listOf("Saladin", "Ayyubid dynasty"),
            uk.pixelinteractor.app.research.WikipediaReader.parseOpenSearch(
                """["saladin",["Saladin","Ayyubid dynasty"],["",""],["https://en.wikipedia.org/wiki/Saladin","https://en.wikipedia.org/wiki/Ayyubid_dynasty"]]"""
            )
        )
    }

    @Test
    fun watson085RequestListBookAndResume() {
        val cleaned = uk.pixelinteractor.app.research.RequestCleaner.cleanUtterance(
            "please could you do a YouTube search for romantic classical music from 1700 to 1800"
        )
        assertTrue(cleaned.lowercase().contains("youtube search for romantic classical music"))
        assertEquals(
            "romantic classical music 1700 to 1800",
            uk.pixelinteractor.app.research.RequestCleaner.youtubeQuery(
                "do a YouTube search for romantic classical music from 1700 to 1800"
            )
        )
        assertEquals(
            "Saladin",
            uk.pixelinteractor.app.research.RequestCleaner.wikiQuery("search Wikipedia for Saladin")
        )
        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("number 2", 10, 0))
        assertEquals(0, uk.pixelinteractor.app.research.ResultPick.index("that one", 10, 0))
        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("open 2", 10, 0))

        val bookFile = java.io.File.createTempFile("watson_book", ".md")
        bookFile.deleteOnExit()
        val book = uk.pixelinteractor.app.research.WikiBook(bookFile)
        assertEquals(1, book.append("Saladin", "Section 1", "Opening section about Saladin.", "https://en.wikipedia.org/wiki/Saladin"))
        assertEquals(2, book.append("Saladin", "Whole article", "Full cleaned article text.", "https://en.wikipedia.org/wiki/Saladin"))
        assertTrue(book.readAloud().contains("2"))
        assertTrue(book.raw().contains("Opening section about Saladin."))

        val hits = listOf(
            uk.pixelinteractor.app.research.YoutubeSearch.Hit("aaaaaaaaaaa", "Lecture one", "Uni", "12:00", "100 views"),
            uk.pixelinteractor.app.research.YoutubeSearch.Hit("bbbbbbbbbbb", "Lecture two", "College", "20:00", "200 views")
        )
        uk.pixelinteractor.app.research.YoutubeHandoff.saveList("Saladin university lecture", hits)
        uk.pixelinteractor.app.research.YoutubeHandoff.play(hits[1], 42)
        uk.pixelinteractor.app.research.SessionHandoff.saveArticle(
            uk.pixelinteractor.app.research.WikipediaReader.Article(
                "Saladin",
                "https://en.wikipedia.org/wiki/Saladin",
                "Saladin was a sultan.",
                listOf("Opening section about Saladin and his rise.")
            )
        )
        uk.pixelinteractor.app.research.YoutubeHandoff.savePosition(42)
        assertEquals(37, uk.pixelinteractor.app.research.YoutubeHandoff.resumeStart())
        assertEquals(0, uk.pixelinteractor.app.research.YoutubeHandoff.rewindSeconds(3))
        assertEquals("Saladin", uk.pixelinteractor.app.research.SessionHandoff.current.title)
        assertTrue(uk.pixelinteractor.app.speech.SpeechErrors.shouldPromptRetry(android.speech.SpeechRecognizer.ERROR_NO_MATCH))
        assertTrue(uk.pixelinteractor.app.speech.SpeechErrors.shouldPromptRetry(android.speech.SpeechRecognizer.ERROR_NETWORK))
    }

    @Test
    fun watson086CurationWebAndPlaylists() {
        val inline = uk.pixelinteractor.app.research.CurationEngine.parse(
            "Bach six cello suites, must include Pablo Casals, high quality"
        )
        assertTrue(inline.query.contains("Bach six cello suites"))
        assertEquals(listOf("Pablo Casals"), inline.mustInclude)
        assertTrue(inline.highQuality)
        val follow = uk.pixelinteractor.app.research.CurationEngine.followUp("only keep ones with lecture")
        assertEquals(listOf("lecture"), follow?.mustInclude)
        val skip = uk.pixelinteractor.app.research.CurationEngine.followUp("skip shorts")
        assertEquals(listOf("shorts"), skip?.mustExclude)

        val rulesFile = java.io.File.createTempFile("watson_rules", ".json")
        rulesFile.deleteOnExit()
        val rules = uk.pixelinteractor.app.research.RuleBook(rulesFile)
        rules.trust("example.org")
        rules.avoid("junk.example")
        val reloaded = uk.pixelinteractor.app.research.RuleBook(rulesFile)
        assertTrue(reloaded.isTrusted("https://example.org/help"))
        assertTrue(reloaded.isAvoided("https://junk.example/x"))
        assertTrue(reloaded.isTrusted("https://support.google.com/pixel"))

        val items = listOf(
            uk.pixelinteractor.app.research.CurationEngine.Item("Bach cello suites Pablo Casals remastered", "complete HD", "https://youtube.com/watch?v=aaaaaaaaaaa", "Casals", "1:20:00", "youtube"),
            uk.pixelinteractor.app.research.CurationEngine.Item("Bach MIDI phone clip #shorts", "rough", "https://youtube.com/watch?v=bbbbbbbbbbb", "Phone", "0:20", "youtube"),
            uk.pixelinteractor.app.research.CurationEngine.Item("Unrelated lecture", "university", "https://youtube.com/watch?v=ccccccccccc", "Uni", "45:00", "youtube")
        )
        val quality = uk.pixelinteractor.app.research.CurationEngine.apply(
            items,
            uk.pixelinteractor.app.research.CurationEngine.Filters("Bach", highQuality = true),
            rules
        )
        assertEquals("Bach cello suites Pablo Casals remastered", quality.items.first().title)
        val none = uk.pixelinteractor.app.research.CurationEngine.apply(
            items,
            uk.pixelinteractor.app.research.CurationEngine.Filters("Bach", mustInclude = listOf("zzzz-no-match")),
            rules
        )
        assertTrue(none.items.isEmpty())
        assertTrue(none.spokenEmpty.contains("stuck") || none.spokenEmpty.contains("None of the results"))
        assertTrue(none.spokenEmpty.contains("filters stay") || none.spokenEmpty.contains("Filters stay") || none.report.contains("Dropped"))

        val links = uk.pixelinteractor.app.research.WikipediaReader.parseExternalLinks(
            """{"query":{"pages":{"1":{"extlinks":[{"*":"https://www.britannica.com/biography/Saladin"},{"*":"https://en.wikipedia.org/wiki/Saladin"},{"*":"https://bbc.co.uk/history"}]}}}}"""
        )
        assertEquals(2, links.size)
        assertTrue(links.none { it.url.contains("wikipedia.org") })
        assertEquals("britannica.com", links.first().title)

        assertEquals("TalkBack Pixel help", uk.pixelinteractor.app.research.WebSearch.queryFrom("web search for TalkBack Pixel help"))
        assertEquals("Android help", uk.pixelinteractor.app.research.WebSearch.queryFrom("search the web for Android help"))
        val webItems = listOf(
            uk.pixelinteractor.app.research.CurationEngine.Item("Random blog", "tips", "https://random.example/help", source = "web"),
            uk.pixelinteractor.app.research.CurationEngine.Item("Pixel TalkBack help", "official", "https://support.google.com/pixel/answer/help", source = "web")
        )
        val ranked = uk.pixelinteractor.app.research.CurationEngine.apply(
            webItems,
            uk.pixelinteractor.app.research.CurationEngine.Filters("TalkBack"),
            reloaded
        )
        assertEquals("https://support.google.com/pixel/answer/help", ranked.items.first().url)

        val playlistFile = java.io.File.createTempFile("watson_playlists", ".json")
        playlistFile.deleteOnExit()
        val store = uk.pixelinteractor.app.research.PlaylistStore(playlistFile)
        val added = store.add(
            "December",
            uk.pixelinteractor.app.research.PlaylistStore.Item("Casals Bach", "https://www.youtube.com/watch?v=aaaaaaaaaaa", "youtube")
        )
        assertTrue(added.second)
        assertEquals(1, added.first.items.size)
        val again = store.add(
            "december",
            uk.pixelinteractor.app.research.PlaylistStore.Item("Second", "https://www.youtube.com/watch?v=bbbbbbbbbbb", "youtube")
        )
        assertTrue(!again.second)
        assertEquals(2, again.first.items.size)
        assertTrue(store.listSpoken().contains("December"))
        assertEquals(2, store.find("December")?.items?.size)
        val created = store.create("January")
        assertTrue(created.second)
        assertTrue(!store.create("january").second)
    }

    @Test
    fun watson087ListenFiltersAndResume() {
        assertTrue(!uk.pixelinteractor.app.speech.SpeechListenPolicy.AUTO_LISTEN)
        assertTrue(uk.pixelinteractor.app.speech.SpeechListenPolicy.mayStartListening(true))
        assertTrue(!uk.pixelinteractor.app.speech.SpeechListenPolicy.mayStartListening(false))
        assertTrue(uk.pixelinteractor.app.speech.SpeechListenPolicy.autoStartPaths().contains("tts-onIdle"))
        assertTrue(uk.pixelinteractor.app.speech.SpeechListenPolicy.failureMessage("permission").contains("denied"))
        assertTrue(uk.pixelinteractor.app.speech.SpeechListenPolicy.failureMessage("no-recognizer").contains("recognizer"))
        assertTrue(uk.pixelinteractor.app.speech.SpeechListenPolicy.failureMessage("cancelled").contains("cancelled"))
        assertTrue(uk.pixelinteractor.app.speech.SpeechListenPolicy.failureMessage("permission").contains("hold to talk", ignoreCase = true))
        assertTrue(!uk.pixelinteractor.app.speech.SpeechListenPolicy.failureMessage("permission").contains("Tap Listen"))

        val both = uk.pixelinteractor.app.research.CurationEngine.parse(
            "Bach cello suites must include Pablo Casals must not include shorts"
        )
        assertEquals("Bach cello suites", both.query)
        assertEquals(listOf("Pablo Casals"), both.mustInclude)
        assertEquals(listOf("shorts"), both.mustExclude)
        val negativeFirst = uk.pixelinteractor.app.research.CurationEngine.parse(
            "Saladin it must not include game it must include crusades"
        )
        assertEquals("Saladin", negativeFirst.query)
        assertEquals(listOf("crusades"), negativeFirst.mustInclude)
        assertEquals(listOf("game"), negativeFirst.mustExclude)
        val emptyTrigger = uk.pixelinteractor.app.research.CurationEngine.parse("Bach must include")
        assertTrue(emptyTrigger.parseError.isNotBlank())

        val rulesFile = java.io.File.createTempFile("watson_rules87", ".json")
        rulesFile.deleteOnExit()
        val rules = uk.pixelinteractor.app.research.RuleBook(rulesFile)
        val items = listOf(
            uk.pixelinteractor.app.research.CurationEngine.Item("Pablo Casals Bach suite", "", "https://example.org/a", source = "youtube"),
            uk.pixelinteractor.app.research.CurationEngine.Item("Bach shorts clip", "", "https://example.org/b", source = "youtube")
        )
        val filtered = uk.pixelinteractor.app.research.CurationEngine.apply(items, both, rules)
        assertEquals(1, filtered.items.size)
        assertEquals("Pablo Casals Bach suite", filtered.items.first().title)
        assertTrue(filtered.dropped.any { it.reason.contains("shorts") || it.reason.contains("missing") })
        assertTrue(filtered.report.contains("Kept"))
        assertTrue(filtered.report.contains("Dropped"))

        uk.pixelinteractor.app.research.StuckSearch.clear()
        val stuck = uk.pixelinteractor.app.research.StuckSearch.mark(
            "Bach cello suites",
            "youtube",
            both,
            "YouTube search",
            "none of the results passed the filters",
            "youtube-search"
        )
        assertTrue(stuck.saved)
        val encoded = uk.pixelinteractor.app.research.StuckSearch.encode()
        uk.pixelinteractor.app.research.StuckSearch.load("")
        uk.pixelinteractor.app.research.StuckSearch.load(encoded)
        assertEquals("Bach cello suites", uk.pixelinteractor.app.research.StuckSearch.current.question)
        assertEquals(listOf("Pablo Casals"), uk.pixelinteractor.app.research.StuckSearch.current.mustInclude)
        assertEquals("web-search", uk.pixelinteractor.app.research.StuckSearch.nextAttempt())
        assertTrue(uk.pixelinteractor.app.research.StuckSearch.resumeSpoken().contains("Coming back"))
        assertTrue(uk.pixelinteractor.app.research.StuckSearch.resumeSpoken().contains("youtube-search"))
    }

    @Test
    fun watson088NaturalExploreRouting() {
        fun appRoute(
            raw: String,
            state: uk.pixelinteractor.app.nav.HeardRoute.State = uk.pixelinteractor.app.nav.HeardRoute.State()
        ): uk.pixelinteractor.app.nav.HeardRoute.Decision {
            val cleaned = uk.pixelinteractor.app.research.RequestCleaner.cleanUtterance(raw).ifBlank { raw }
            CommandParser.parse(cleaned)
            return uk.pixelinteractor.app.nav.HeardRoute.decide(cleaned, state)
        }

        data class Case(
            val spoken: String,
            val action: uk.pixelinteractor.app.nav.HeardRoute.Action,
            val topicContains: String = "",
            val state: uk.pixelinteractor.app.nav.HeardRoute.State = uk.pixelinteractor.app.nav.HeardRoute.State()
        )

        val cases = listOf(
            Case("search for deep military strategy", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "deep military strategy"),
            Case("I want to explore deep military strategy", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "deep military strategy"),
            Case("Wikipedia, deep military strategy", uk.pixelinteractor.app.nav.HeardRoute.Action.WIKI_SEARCH, "deep military strategy"),
            Case("tell me about Saladin on Wikipedia", uk.pixelinteractor.app.nav.HeardRoute.Action.WIKI_SEARCH, "Saladin"),
            Case("YouTube Bach cello suites", uk.pixelinteractor.app.nav.HeardRoute.Action.YOUTUBE_SEARCH, "Bach cello suites"),
            Case("wiki pedia saladin", uk.pixelinteractor.app.nav.HeardRoute.Action.WIKI_SEARCH, "saladin"),
            Case("look up wikipedian about crusades", uk.pixelinteractor.app.nav.HeardRoute.Action.WIKI_SEARCH, "crusades"),
            Case("you tube romantic classical music", uk.pixelinteractor.app.nav.HeardRoute.Action.YOUTUBE_SEARCH, "romantic classical music"),
            Case("what is quantum computing", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "quantum computing"),
            Case("find me roman pottery", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "roman pottery"),
            Case("can you find the battle of hastings", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "battle of hastings"),
            Case("look up Ada Lovelace", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "Ada Lovelace"),
            Case("Watson tell me about Nelson", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "Nelson"),
            Case("deep military strategy", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "deep military strategy"),
            Case("tell me about chess openings", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "chess openings"),
            Case("search for skipper boats", uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE, "skipper boats"),
            Case(
                "search for Bach cello suites must include Pablo Casals must not include shorts",
                uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE,
                "Bach cello suites"
            ),
            Case(
                "tell me about Saladin on Wikipedia must include crusades must not include game",
                uk.pixelinteractor.app.nav.HeardRoute.Action.WIKI_SEARCH,
                "Saladin"
            ),
            Case("Wikipedia", uk.pixelinteractor.app.nav.HeardRoute.Action.WIKI_HOME),
            Case("go on wikipedia", uk.pixelinteractor.app.nav.HeardRoute.Action.WIKI_HOME),
            Case("search", uk.pixelinteractor.app.nav.HeardRoute.Action.ASK_TOPIC),
            Case("look up", uk.pixelinteractor.app.nav.HeardRoute.Action.ASK_TOPIC),
            Case("stop", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("go to sleep", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("come back", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("skip this", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("back to the article", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("trust this site", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("avoid this site", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("add this to December", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("list my playlists", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case("read my book", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL),
            Case(
                "number 2",
                uk.pixelinteractor.app.nav.HeardRoute.Action.RESULT_PICK,
                state = uk.pixelinteractor.app.nav.HeardRoute.State(listActive = true, listSize = 5)
            ),
            Case(
                "must not include shorts",
                uk.pixelinteractor.app.nav.HeardRoute.Action.CURATION_FOLLOW_UP,
                state = uk.pixelinteractor.app.nav.HeardRoute.State(listActive = true, listSize = 5)
            ),
            Case(
                "Saladin",
                uk.pixelinteractor.app.nav.HeardRoute.Action.EXPLORE,
                "Saladin",
                uk.pixelinteractor.app.nav.HeardRoute.State(awaitingTopic = true)
            ),
            Case("web search for TalkBack Pixel help", uk.pixelinteractor.app.nav.HeardRoute.Action.WEB_SEARCH, "TalkBack Pixel help"),
            Case("open youtube history", uk.pixelinteractor.app.nav.HeardRoute.Action.CONTROL)
        )
        assertTrue(cases.size >= 25)
        for (case in cases) {
            val decision = appRoute(case.spoken, case.state)
            assertEquals(case.spoken, case.action, decision.action)
            if (case.topicContains.isNotBlank()) {
                assertTrue(
                    "${case.spoken} topic was ${decision.topic}",
                    decision.topic.contains(case.topicContains, ignoreCase = true)
                )
            }
            if (case.topicContains.contains("deep")) {
                assertTrue(decision.topic.contains("deep", ignoreCase = true))
            }
        }

        val filtered = appRoute("search for Bach cello suites must include Pablo Casals must not include shorts")
        assertEquals(listOf("Pablo Casals"), filtered.filters.mustInclude)
        assertEquals(listOf("shorts"), filtered.filters.mustExclude)
        assertTrue(filtered.fallbackWeb)

        val wikiFiltered = appRoute("tell me about Saladin on Wikipedia must include crusades must not include game")
        assertEquals(listOf("crusades"), wikiFiltered.filters.mustInclude)
        assertEquals(listOf("game"), wikiFiltered.filters.mustExclude)

        val skipper = uk.pixelinteractor.app.research.CurationEngine.parse("search for skipper boats")
        assertTrue(skipper.mustExclude.isEmpty())
        assertTrue(skipper.query.contains("skipper"))

        assertEquals("deep military strategy", uk.pixelinteractor.app.research.RequestCleaner.topicFrom("search for deep military strategy"))
        assertTrue(uk.pixelinteractor.app.research.RequestCleaner.keywords("What is the deep military strategy of Rome?").contains("deep"))
        assertTrue(!uk.pixelinteractor.app.research.RequestCleaner.keywords("What is the deep military strategy of Rome?").contains("what"))

        val idleFail = uk.pixelinteractor.app.nav.HeardRoute.unhandledSpoken("mmm", listActive = false)
        assertTrue(idleFail.contains("I heard: mmm"))
        assertTrue(!idleFail.contains("a number"))
        val listFail = uk.pixelinteractor.app.nav.HeardRoute.unhandledSpoken("mmm", listActive = true)
        assertTrue(listFail.contains("a number"))

        assertEquals(ParsedCommand.Kind.STOP_SPEAKING, CommandParser.parse("stop").kind)
        assertEquals(ParsedCommand.Kind.GO_TO_SLEEP, CommandParser.parse("go to sleep").kind)
        assertEquals(ParsedCommand.Kind.SKIP_THIS, CommandParser.parse("skip this").kind)
        assertEquals(ParsedCommand.Kind.WIKI_LOOKUP, CommandParser.parse("Wikipedia").kind)
        assertEquals("", CommandParser.parse("Wikipedia").argument)
        assertEquals(ParsedCommand.Kind.RETURN_ARTICLE, CommandParser.parse("back to wikipedia").kind)
        assertEquals(ParsedCommand.Kind.YOUTUBE_REFUSED, CommandParser.parse("open youtube history").kind)
        assertEquals(
            uk.pixelinteractor.app.nav.HeardRoute.Action.UNHANDLED,
            appRoute("number 2").action
        )
        assertTrue(!HeardRoute.unhandledSpoken("number 2", listActive = false).contains("a number"))
    }

    @Test
    fun watson089HoldToTalkAndCatchingFixes() {
        fun realRoute(
            raw: String,
            state: HeardRoute.State = HeardRoute.State()
        ): HeardRoute.Decision {
            HeardEntry.clean(raw)
            return HeardEntry.route(raw, state)
        }

        assertEquals(HeardRoute.Action.EXPLORE, realRoute("research saladin").action)
        assertTrue(realRoute("research saladin").topic.contains("saladin", ignoreCase = true))
        assertEquals(HeardRoute.Action.EXPLORE, realRoute("research on saladin").action)
        assertTrue(realRoute("research on saladin").topic.contains("saladin", ignoreCase = true))
        assertEquals(HeardRoute.Action.EXPLORE, realRoute("study earliest pottery").action)
        assertTrue(realRoute("study earliest pottery").topic.contains("pottery", ignoreCase = true))
        assertEquals(HeardRoute.Action.EXPLORE, realRoute("do some research on deep military strategy").action)
        assertTrue(realRoute("do some research on deep military strategy").topic.contains("deep military strategy", ignoreCase = true))
        val filtered = realRoute("research Bach cello suites must include Pablo Casals must not include shorts")
        assertEquals(HeardRoute.Action.EXPLORE, filtered.action)
        assertEquals(listOf("Pablo Casals"), filtered.filters.mustInclude)
        assertEquals(listOf("shorts"), filtered.filters.mustExclude)

        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("2", 5, 0))
        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("two", 5, 0))
        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("number 2", 5, 0))
        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("open 2", 5, 0))
        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("read 2", 5, 0))
        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("play two", 5, 0))
        assertEquals(0, uk.pixelinteractor.app.research.ResultPick.index("the first one", 5, 0))
        assertEquals(1, uk.pixelinteractor.app.research.ResultPick.index("second", 5, 0))
        assertEquals(2, uk.pixelinteractor.app.research.ResultPick.index("third one", 5, 0))
        assertEquals(null, uk.pixelinteractor.app.research.ResultPick.index("World War 2", 5, 0))
        assertEquals(
            HeardRoute.Action.EXPLORE,
            realRoute("World War 2", HeardRoute.State(listActive = true, listSize = 5)).action
        )
        assertEquals(
            HeardRoute.Action.RESULT_PICK,
            realRoute("number 2", HeardRoute.State(listActive = true, listSize = 5)).action
        )

        assertEquals(HeardRoute.Action.YOUTUBE_ASK, realRoute("YouTube").action)
        val youtubeFollow = realRoute(
            "Bach cello suites",
            HeardRoute.State(awaitingTopic = true, awaitingYoutube = true)
        )
        assertEquals(HeardRoute.Action.YOUTUBE_SEARCH, youtubeFollow.action)
        assertTrue(youtubeFollow.topic.contains("Bach cello suites", ignoreCase = true))

        val many = (1..8).map {
            uk.pixelinteractor.app.research.WikipediaReader.Candidate("Title $it", "Snippet long enough for a Wikipedia result number $it.", "https://en.wikipedia.org/wiki/T$it")
        }
        val spoken = uk.pixelinteractor.app.research.WikipediaReader.spokenCandidates(many)
        assertTrue(spoken.contains("1. Title 1"))
        assertTrue(spoken.contains("5. Title 5"))
        assertTrue(!spoken.contains("6. Title 6"))

        val machine = uk.pixelinteractor.app.speech.HoldToTalkMachine(minHoldMs = 200, maxRestarts = 3, resultTimeoutMs = 1000)
        val press = machine.onPress(0)
        assertTrue(press.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StartRecognizer))
        assertTrue(machine.onReady(10).contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.ReadyCue))
        machine.onPartial("deep military", 100)
        val restart = machine.onFinal("deep military strategy", 200)
        assertTrue(restart.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.RestartSegment))
        machine.onPartial("on Wikipedia", 400)
        val release = machine.onRelease(800)
        assertTrue(release.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.ReleaseCue))
        assertTrue(release.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StopListening))
        assertTrue(release.none { it is uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send })
        val arrived = machine.onFinal("on Wikipedia", 850)
        val sent = arrived.filterIsInstance<uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send>().single()
        assertEquals("deep military strategy on Wikipedia", sent.text)
        assertTrue(machine.onFinal("late duplicate", 900).isEmpty())

        val partialMachine = uk.pixelinteractor.app.speech.HoldToTalkMachine(minHoldMs = 200)
        partialMachine.onPress(0)
        partialMachine.onReady(10)
        partialMachine.onPartial("search for saladin", 100)
        val wait = partialMachine.onRelease(500)
        assertTrue(wait.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StopListening))
        val fallback = partialMachine.onTimeout()
        assertEquals(
            "search for saladin",
            fallback.filterIsInstance<uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send>().single().text
        )
        assertTrue(partialMachine.onFinal("search for saladin later", 1600).isEmpty())

        val readyFinal = uk.pixelinteractor.app.speech.HoldToTalkMachine(minHoldMs = 200, maxRestarts = 0)
        readyFinal.onPress(0)
        readyFinal.onFinal("already done", 100)
        val immediate = readyFinal.onRelease(600)
        assertEquals(
            "already done",
            immediate.filterIsInstance<uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send>().single().text
        )
        assertTrue(immediate.none { it == uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StopListening })

        val shortTap = uk.pixelinteractor.app.speech.HoldToTalkMachine(minHoldMs = 280)
        shortTap.onPress(0)
        val kept = shortTap.onRelease(50)
        assertTrue(kept.none { it == uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Cancel })
        assertEquals(uk.pixelinteractor.app.speech.HoldToTalkMachine.Phase.TOGGLE_LISTENING, shortTap.phase)

        val toggle = uk.pixelinteractor.app.speech.HoldToTalkMachine(minHoldMs = 280)
        assertTrue(toggle.onToggle(0).contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StartRecognizer))
        toggle.onFinal("toggle words", 200)
        val toggleWait = toggle.onToggle(400)
        assertTrue(toggleWait.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StopListening))
        val toggleDone = toggle.onFinal("", 450)
        assertEquals(
            "toggle words",
            toggleDone.filterIsInstance<uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send>().single().text
        )

        val silence = uk.pixelinteractor.app.speech.HoldToTalkMachine(minHoldMs = 200)
        silence.onPress(0)
        silence.onPartial("hello", 100)
        val earlyEnd = silence.onFinal("hello there", 200)
        assertTrue(earlyEnd.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.RestartSegment))
        assertTrue(silence.onTick(3199).isEmpty())
        val silenceWait = silence.onTick(3200)
        assertTrue(silenceWait.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StopListening))
        assertTrue(silenceWait.none { it is uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send })
        val silenceEnd = silence.onFinal("hello there", 3300)
        assertEquals(
            "hello there",
            silenceEnd.filterIsInstance<uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send>().single().text
        )
        assertTrue(silence.onRelease(3400).isEmpty())
        assertTrue(silence.onFinal("should ignore", 3500).isEmpty())

        val toggleSilence = uk.pixelinteractor.app.speech.HoldToTalkMachine(minHoldMs = 200)
        toggleSilence.onToggle(0)
        toggleSilence.onPartial("toggle pause", 50)
        assertTrue(toggleSilence.onSegmentEnded(100, silence = true).contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.RestartSegment))
        assertTrue(toggleSilence.onTick(3099).isEmpty())
        val toggleSilenceWait = toggleSilence.onTick(3100)
        assertTrue(toggleSilenceWait.contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StopListening))
        val toggleSilenceEnd = toggleSilence.onFinal("toggle pause", 3200)
        assertEquals(
            "toggle pause",
            toggleSilenceEnd.filterIsInstance<uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send>().single().text
        )
        assertEquals(uk.pixelinteractor.app.speech.HoldToTalkMachine.Phase.IDLE, toggleSilence.phase)
        assertTrue(toggleSilence.onToggle(3100).contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.StartRecognizer))

        val noSpeech = uk.pixelinteractor.app.speech.HoldToTalkMachine(startWaitMs = 8000)
        noSpeech.onPress(0)
        assertTrue(noSpeech.onTick(7999).isEmpty())
        val none = noSpeech.onTick(8000)
        assertTrue(none.filterIsInstance<uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Speak>().single().message.contains("did not hear"))
        assertEquals(3000L, uk.pixelinteractor.app.speech.HoldToTalkMachine.SILENCE_MS)

        val paused = uk.pixelinteractor.app.speech.HoldToTalkMachine()
        paused.onPress(0)
        assertTrue(paused.onPause().contains(uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Cancel))
        assertEquals(uk.pixelinteractor.app.speech.HoldToTalkMachine.Phase.IDLE, paused.phase)

        assertEquals(
            "Talk to Watson. Double tap, then speak. Double tap again or pause three seconds to send.",
            uk.pixelinteractor.app.speech.HoldToTalkButton.LABEL
        )
        assertTrue(!uk.pixelinteractor.app.speech.SpeechListenPolicy.AUTO_LISTEN)
    }

    @Test
    fun watson090TalkCommands() {
        fun kind(raw: String) = uk.pixelinteractor.app.talk.TalkCommands.parse(raw).kind
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO, kind("go to bbc"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO, kind("open guardian"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO, kind("visit wikipedia"))
        assertTrue(uk.pixelinteractor.app.talk.TalkCommands.looksLikeDomain("bbc dot co dot uk"))
        assertEquals("bbc.co.uk", uk.pixelinteractor.app.talk.TalkCommands.spokenAddress("bbc dot co dot uk"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.WEB_SEARCH, kind("search the web for saladin"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.BACK, kind("go back"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.FORWARD, kind("go forward"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.RELOAD, kind("reload"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.NEXT, kind("more"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PREVIOUS, kind("previous"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.AGAIN, kind("again"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.HEADINGS, kind("headings"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.LINKS, kind("links"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.CLICK, kind("click continue"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.CLICK, kind("follow user guide"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.FORM, kind("what's on the form"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.TYPE_INTO, kind("type hello into email"))
        assertEquals("hello", uk.pixelinteractor.app.talk.TalkCommands.parse("type hello into email").argument)
        assertEquals("email", uk.pixelinteractor.app.talk.TalkCommands.parse("type hello into email").target)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.TYPE, kind("type hello"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SELECT_FROM, kind("select blue from colour"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.TICK, kind("tick newsletter"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.UNTICK, kind("untick newsletter"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.CLEAR, kind("clear email"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PAGE_SEARCH, kind("search this page for ships"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SUBMIT, kind("submit"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SET_SLIDER, kind("set volume slider to 50 percent"))
        assertEquals(50, uk.pixelinteractor.app.talk.TalkCommands.parse("set volume slider to 50 percent").number)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.VOLUME_UP, kind("increase volume"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PAGE_VOLUME_UP, kind("page volume up"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PLAY, kind("play"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.VOLUME_UP, kind("volume up"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SET_VOLUME, kind("set volume to 4"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SAVE_THIS, kind("save this"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SAVE_PAGE, kind("save this page"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.REMEMBER, kind("remember that the meeting is Tuesday"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.READ_NOTES, kind("read my notes"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.DELETE_NOTE, kind("delete my last note"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("2"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.RESEARCH, kind("deep military strategy"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.RESEARCH, kind("World War 2"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("open 2"))
        assertEquals(2, uk.pixelinteractor.app.talk.TalkCommands.parse("open 2").number)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("open the first one"))
        assertEquals(1, uk.pixelinteractor.app.talk.TalkCommands.parse("open the first one").number)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("open two"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("click 3"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("link 3"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("read the second one"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("go to 2"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("choose 2"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.JUMP_HEADING, kind("go to heading 2"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO, kind("take me to bbc"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO, kind("please go on wikipedia"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.CLICK, kind("click on continue"))
        assertEquals("continue", uk.pixelinteractor.app.talk.TalkCommands.parse("click the continue button").argument)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.VOLUME_UP, kind("louder"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.VOLUME_DOWN, kind("turn the volume down"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.STOP, kind("stop"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.NEXT, kind("read this page"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.LINKS, kind("what can I click"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PAGE_SEARCH, kind("search this site for ships"))
        assertEquals("Ahsan@example.org", uk.pixelinteractor.app.talk.TalkCommands.parse("type Ahsan@example.org in the email box").argument)
        assertEquals("email", uk.pixelinteractor.app.talk.TalkCommands.parse("type Ahsan@example.org in the email box").target)
        assertEquals("Hello there", uk.pixelinteractor.app.talk.TalkCommands.parse("write Hello there into notes").argument)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.TICK, kind("check newsletter"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.UNTICK, kind("uncheck newsletter"))
        assertEquals("Keep the BBC note.", uk.pixelinteractor.app.talk.TalkCommands.parse("remember Keep the BBC note.").argument)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO, kind("can you open bbc please."))
        val mixed = uk.pixelinteractor.app.talk.ResearchSearch.decodeUrl("https://duckduckgo.com/l/?uddg=https%3A%2F%2Fwww.bbc.co.uk%2F")
        assertEquals("https://www.bbc.co.uk/", mixed)
        assertEquals(
            "https://www.bbc.co.uk/",
            uk.pixelinteractor.app.talk.ResearchSearch.decodeUrl("https://www.google.com/url?q=https://www.bbc.co.uk/&sa=U")
        )
        val bing = "a1" + java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("https://www.bbc.co.uk/".toByteArray())
        assertEquals(
            "https://www.bbc.co.uk/",
            uk.pixelinteractor.app.talk.ResearchSearch.decodeUrl("https://www.bing.com/ck/a?u=$bing")
        )
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO, kind("I'd like to visit wikipedia"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.CLICK, kind("press on continue"))
        assertEquals("blue", uk.pixelinteractor.app.talk.TalkCommands.parse("select blue").argument)
        assertEquals("Tuesday meeting", uk.pixelinteractor.app.talk.TalkCommands.parse("save note Tuesday meeting").argument)
        assertTrue(uk.pixelinteractor.app.talk.ResearchSearch.googleUrl("saladin").contains("hl=en-GB"))
        assertTrue(uk.pixelinteractor.app.talk.ResearchSearch.bingUrl("saladin").contains("form=QBLH"))
        assertTrue(uk.pixelinteractor.app.talk.ResearchSearch.bingUrl("saladin").contains("mkt=en-GB"))
        assertEquals("https://www.bbc.com/news", uk.pixelinteractor.app.talk.PageDriver.httpsUrl("http://www.bbc.com/news"))
        val junk = uk.pixelinteractor.app.research.WebSearch.Hit("Expedia", "https://www.expedia.com/", "hotels")
        val good = uk.pixelinteractor.app.research.WebSearch.Hit("Stoicism", "https://en.wikipedia.org/wiki/Stoicism", "philosophy")
        assertTrue(!uk.pixelinteractor.app.research.WebSearch.relevant(junk, "stoicism"))
        assertTrue(uk.pixelinteractor.app.research.WebSearch.relevant(good, "stoicism"))
        assertTrue(uk.pixelinteractor.app.research.WebSearch.keepEngine(listOf(junk, junk, junk), "stoicism").isEmpty())
        val urlSafe = "a1" + java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("https://www.bbc.co.uk/news".toByteArray())
        assertEquals(
            "https://www.bbc.co.uk/news",
            uk.pixelinteractor.app.talk.ResearchSearch.decodeUrl("https://www.bing.com/ck/a?u=$urlSafe")
        )
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("the first one"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PICK, kind("first one"))
        assertEquals(1, uk.pixelinteractor.app.talk.TalkCommands.parse("open the first result").number)
        assertEquals(2, uk.pixelinteractor.app.talk.TalkCommands.parse("result 2").number)
        assertEquals(2, uk.pixelinteractor.app.talk.TalkCommands.parse("option 2").number)
        assertEquals(2, uk.pixelinteractor.app.talk.TalkCommands.parse("select 2").number)
        assertEquals(2, uk.pixelinteractor.app.talk.TalkCommands.parse("tap 2").number)
        assertEquals(2, uk.pixelinteractor.app.talk.TalkCommands.parse("item 2").number)
        assertEquals(10, uk.pixelinteractor.app.talk.TalkCommands.parse("tenth").number)
        assertEquals(12, uk.pixelinteractor.app.talk.TalkCommands.parse("twelve").number)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SET_VOLUME, kind("set the volume to 4"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SET_VOLUME, kind("volume 4"))
        assertTrue(uk.pixelinteractor.app.talk.TalkCommands.parse("volume 50 percent").percent)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.VOLUME_UP, kind("turn up the volume"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.VOLUME_DOWN, kind("lower the volume"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.MUTE, kind("mute"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PAGE_VOLUME_UP, kind("turn the page volume up"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PAGE_VOLUME_SET, kind("page volume 40"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.CLICK, kind("tap continue"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.FORM, kind("what is on this form"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.FORM, kind("fields"))
        assertEquals("hello", uk.pixelinteractor.app.talk.TalkCommands.parse("enter hello into email").argument)
        assertEquals("email", uk.pixelinteractor.app.talk.TalkCommands.parse("fill in email with hello").target)
        assertEquals("hello", uk.pixelinteractor.app.talk.TalkCommands.parse("fill in email with hello").argument)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.TICK, kind("turn on newsletter"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.UNTICK, kind("switch off newsletter"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SELECT_FROM, kind("set colour to blue"))
        assertEquals("blue", uk.pixelinteractor.app.talk.TalkCommands.parse("set colour to blue").argument)
        assertEquals("colour", uk.pixelinteractor.app.talk.TalkCommands.parse("set colour to blue").target)
        assertEquals("email", uk.pixelinteractor.app.talk.TalkCommands.parse("clear the email box").argument)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SAVE_PAGE, kind("save the page"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.SAVE_THIS, kind("save it"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.READ_NOTES, kind("my notes"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.BACK, kind("go back a page"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.MORE_LINKS, kind("next page of links"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.NEXT, kind("scroll down"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.PREVIOUS, kind("scroll up"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.HELP, kind("what can I say"))
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.GO_TO, kind("go to bbc website"))
        assertEquals("bbc", uk.pixelinteractor.app.talk.TalkCommands.parse("go to bbc website").argument)
        assertEquals(uk.pixelinteractor.app.talk.TalkCommands.Kind.RESEARCH, kind("tell me about saladin"))
        val bingHtml = """
            <ol id="b_results"><li class="b_algo"><h2><a href="https://www.bing.com/ck/a?u=a1${java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("https://www.bbc.co.uk/".toByteArray())}">BBC News</a></h2><div class="b_caption"><p>British news</p></div></li></ol>
        """.trimIndent()
        val bingHits = uk.pixelinteractor.app.research.WebSearch.parseBing(bingHtml)
        assertEquals("BBC News", bingHits.first().title)
        assertEquals("https://www.bbc.co.uk/", bingHits.first().url)
        assertTrue(bingHits.first().snippet.contains("British news"))
        val filtered = uk.pixelinteractor.app.research.CurationEngine.parse(
            "deep military strategy must include strategy must not include game"
        )
        assertEquals(listOf("strategy"), filtered.mustInclude)
        assertEquals(listOf("game"), filtered.mustExclude)

        val notesFile = java.io.File.createTempFile("watson_notes", ".txt")
        notesFile.deleteOnExit()
        val notes = uk.pixelinteractor.app.talk.TalkNotes(notesFile)
        notes.add("BBC", "https://www.bbc.co.uk", "Opening passage")
        notes.add("Note", "", "remember this")
        assertTrue(notes.readAloud().contains("Opening passage"))
        assertTrue(notes.deleteLast())
        assertTrue(!notes.readAloud().contains("remember this"))
        val reloaded = uk.pixelinteractor.app.talk.TalkNotes(notesFile)
        assertTrue(reloaded.readAloud().contains("BBC"))
    }
}
