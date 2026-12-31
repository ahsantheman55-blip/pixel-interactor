package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.talk.SageClient
import uk.pixelinteractor.app.talk.SagePlan
import uk.pixelinteractor.app.talk.Watson10

class Version41Test {
    @Test
    fun commandsOutsideSessionRunAndFreeSpeechIsIgnored() {
        val none = Watson10.State()
        assertEquals("command", Watson10.decide("tap 3", none).action)
        assertEquals("command", Watson10.decide("next heading", none).action)
        assertEquals("command", Watson10.decide("fire up youtube", none).action)
        assertEquals("command", Watson10.decide("google tides in dover", none).action)
        assertEquals("command", Watson10.decide("ask grok about the silk road", none).action)
        assertEquals("command", Watson10.decide("back to watson", none).action)
        assertEquals("next-ai", Watson10.decide("next AI", none).action)
        assertEquals("send-again", Watson10.decide("send that again", none).action)
        assertTrue(Watson10.decide("the weather is nice today", none).ignore)
        // After end command, a chained command runs without opening the mode again.
        var s = Watson10.apply(none, Watson10.decide("command mode", none))
        s = Watson10.apply(s, Watson10.decide("end command", s))
        assertEquals(Watson10.Session.NONE, s.session)
        assertEquals("command", Watson10.decide("scroll down", s).action)
        // Dictation still records words, including command-like words.
        val d = Watson10.apply(none, Watson10.decide("dictation mode", none))
        assertEquals("dictate", Watson10.decide("tap 3", d).action)
    }

    @Test
    fun stuckFallbackCanBeLeft() {
        val stuck = Watson10.State(stuck = true)
        val stop = Watson10.decide("stop", stuck)
        assertEquals("stop", stop.action)
        assertFalse(Watson10.apply(stuck, stop).stuck)
        val mode = Watson10.decide("command mode", stuck)
        assertEquals("open-command", mode.action)
        assertFalse(Watson10.apply(stuck, mode).stuck)
        assertEquals("stuck-ready", Watson10.decide("ready", stuck).action)
        assertEquals("next-ai", Watson10.decide("next AI", stuck).action)
        assertEquals("stuck-wait", Watson10.decide("what time is it", stuck).action)
    }

    @Test
    fun collectWithTopicGoesToBrief() {
        val cmd = Watson10.apply(Watson10.State(), Watson10.decide("command mode", Watson10.State()))
        val d = Watson10.decide("collect links about roman coins", cmd)
        assertEquals("brief-add", d.action)
        assertEquals("collect", Watson10.apply(cmd, d).brief.intent)
        assertEquals("command", Watson10.decide("collect links", cmd).action)
        assertEquals("command", Watson10.decide("collect", cmd).action)
        assertEquals("command", Watson10.decide("collect links", Watson10.State()).action)
        assertEquals("parked", Watson10.decide("switch to nano", Watson10.State()).action)
    }

    @Test
    fun sageReplyParsingAndFallbackPhrases() {
        val p = SagePlan.parse("Sure! {\"action\":\"launch_app\",\"app\":\"YouTube\",\"query\":\"\",\"say\":\"Opening YouTube.\"}")
        assertEquals(SagePlan.Action.LAUNCH_APP, p.action)
        assertEquals("YouTube", p.app)
        assertEquals(SagePlan.Action.GOOGLE_SEARCH, SagePlan.parse("{\"action\":\"google_search\",\"query\":\"iron bridge\"}").action)
        assertEquals(SagePlan.Action.NONE, SagePlan.parse("I cannot help").action)
        assertEquals("youtube", SagePlan.looseLaunchTarget("could you fire up YouTube"))
        assertEquals("tides in dover", SagePlan.looseSearchQuery("google tides in Dover"))
        assertEquals("the silk road", SagePlan.grokQuery("ask Grok about the silk road"))
        val apps = listOf("YouTube" to "com.google.android.youtube", "Grok" to "ai.x.grok", "PocketPal AI" to "com.pocketpal")
        assertEquals("com.google.android.youtube", SagePlan.bestApp("you tube".replace(" ", ""), apps)?.second)
        assertEquals("ai.x.grok", SagePlan.bestApp("Grok app", apps)?.second)
        assertEquals(listOf("https://example.org/a", "https://example.org/b"), SagePlan.referenceLinks("See https://example.org/a. Also https://example.org/b)"))
    }

    @Test
    fun sageRequestFormatMatchesPocketPal() {
        val body = SageClient.requestBody("sys", "hello", "", 100)
        assertTrue(body.contains("\"messages\""))
        assertTrue(body.contains("\"role\":\"system\""))
        assertTrue(body.contains("\"enable_thinking\":false"))
        assertFalse(body.contains("\"model\""))
        assertTrue(SageClient.requestBody("s", "u", "nanbeige", 10).contains("\"model\":\"nanbeige\""))
        assertEquals("ok", SageClient.parseContent("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"ok\"}}]}"))
        assertEquals("I can't reach Sage. Turn on PocketPal's local server.", SageClient.UNREACHABLE_SPEECH)
    }
}
