package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.music.MusicRecommender
import uk.pixelinteractor.app.nav.CommandParser
import uk.pixelinteractor.app.nav.ParsedCommand
import uk.pixelinteractor.app.profile.FieldMatcher
import uk.pixelinteractor.app.research.GrokClient
import uk.pixelinteractor.app.research.GrokGate
import uk.pixelinteractor.app.research.GrokPlanParser
import uk.pixelinteractor.app.research.OfflineJudge
import uk.pixelinteractor.app.store.DayPlan
import uk.pixelinteractor.app.store.SavedItem
import uk.pixelinteractor.app.store.ShortItem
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
        assertEquals(ParsedCommand.Kind.CHOOSE_THIS, CommandParser.parse("choose this one").kind)
        assertEquals(ParsedCommand.Kind.SAVE_WHERE_WE_WERE, CommandParser.parse("save where we were").kind)
        assertEquals(ParsedCommand.Kind.CARRY_ON_RESEARCH, CommandParser.parse("can we carry on with that research").kind)
        assertEquals(ParsedCommand.Kind.LOST_REROUTE, CommandParser.parse("I'm lost").kind)
        assertEquals(ParsedCommand.Kind.LIKE_THIS, CommandParser.parse("I like this").kind)
        assertEquals(ParsedCommand.Kind.RESEARCH, CommandParser.parse("find a really good accessible introduction to C++").kind)
        assertEquals(ParsedCommand.Kind.SCREEN_READER_REFUSED, CommandParser.parse("full screen reader").kind)
        assertEquals(ParsedCommand.Kind.YOUTUBE_REFUSED, CommandParser.parse("open youtube history").kind)
        assertEquals(ParsedCommand.Kind.ASK_GROK, CommandParser.parse("ring grok").kind)
        assertEquals(ParsedCommand.Kind.ASK_GROK, CommandParser.parse("ring grok about accessible C++").kind)
        assertEquals("about accessible c++", CommandParser.parse("ring grok about accessible C++").argument)
        assertEquals(ParsedCommand.Kind.SKIP_GROK, CommandParser.parse("don't ring Grok").kind)
        assertEquals(ParsedCommand.Kind.SKIP_GROK, CommandParser.parse("don't use Grok").kind)
        assertEquals(ParsedCommand.Kind.RESEARCH, CommandParser.parse("find a C++ introduction don't ring Grok").kind)
        assertEquals(ParsedCommand.Kind.FOLLOW_PLAN, CommandParser.parse("follow the plan").kind)
        assertEquals(true, GrokGate.refuses("don't ring Grok"))
        assertEquals(true, GrokGate.asksAgain("ring grok about history"))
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
        val list = OfflineJudge.shortlist(
            "accessible introduction to C++",
            decoded.items,
            8
        )
        assertTrue(list.isNotEmpty())
        assertTrue(list.size <= 10)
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
        assertEquals("grok-2-latest", GrokClient.MODEL)
        val planReply = GrokClient.askPlan("", "rank these notes", "2026-12-27")
        assertEquals(false, planReply.first.ok)
        assertEquals(null, planReply.second)
    }
}
