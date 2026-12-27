package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.pixelinteractor.app.nav.CommandParser
import uk.pixelinteractor.app.nav.ParsedCommand
import uk.pixelinteractor.app.profile.FieldMatcher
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
}
