package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.research.ControlBook
import uk.pixelinteractor.app.talk.BriefAim
import uk.pixelinteractor.app.talk.CommandVocab
import uk.pixelinteractor.app.talk.PhoneControl
import uk.pixelinteractor.app.talk.Watson10
import uk.pixelinteractor.app.talk.WatsonLog
import java.io.File

class Version40Test {
    @Test
    fun livePathModesBriefAndSend() {
        var state = Watson10.State()
        assertEquals("command", Watson10.decide("tap 2", state).action) // v41: commands outside a session now run
        assertEquals("command", Watson10.decide("search roman coins", state).action) // v41
        val open = Watson10.decide("command mode", state)
        assertEquals("open-command", open.action)
        state = Watson10.apply(state, open)
        assertEquals("command", Watson10.decide("tap 2", state).action)
        assertEquals("command", Watson10.decide("click Search", state).action)
        val added = Watson10.decide("research roman coins", state)
        assertEquals("brief-add", added.action)
        state = Watson10.apply(state, added)
        assertEquals("research", state.brief.intent)
        val ended = Watson10.decide("end command", state)
        state = Watson10.apply(state, ended)
        assertEquals(Watson10.Session.NONE, state.session)
        assertTrue(state.brief.waiting)
        assertEquals("send", Watson10.decide("Watson send", state).action)
        assertEquals("send", Watson10.decide("here, send", state).action)
        assertFalse(Watson10.isSend("I know the answer", true) && Watson10.wholeWord("I know the answer", "now"))
        assertTrue(Watson10.isSend("now", true))
        assertFalse(Watson10.decide("okay", Watson10.State()).action == "send")
        val dict = Watson10.decide("dictation mode", Watson10.State())
        var d = Watson10.apply(Watson10.State(), dict)
        assertEquals("dictate", Watson10.decide("tap the search button", d).action)
        d = Watson10.apply(d, Watson10.decide("roman coins", d))
        d = d.copy(brief = d.brief.copy(dictation = "roman coins"))
        d = Watson10.apply(d, Watson10.decide("end dictation", d))
        assertEquals(BriefAim.Dest.WEB, BriefAim.aim(d.brief).dest)
        val research = Watson10.Brief(intent = "research", commands = listOf("research roman coins"), waiting = true)
        assertEquals(BriefAim.Dest.GROK, BriefAim.aim(research).dest)
        val hobby = Watson10.Brief(intent = "search", dictation = "hobby woodworking videos", waiting = true)
        assertEquals(BriefAim.Dest.YOUTUBE, BriefAim.aim(hobby).dest)
        val sharp = Watson10.Brief(intent = "search", commands = listOf("sharp search weather"), waiting = true)
        assertEquals(BriefAim.Dest.FREE_AI, BriefAim.aim(sharp).dest)
        assertEquals("delete-all", Watson10.decide("delete everything", state.copy(session = Watson10.Session.COMMAND)).action)
        assertEquals("parked", Watson10.decide("try nano", state.copy(session = Watson10.Session.COMMAND)).action)
        assertEquals("old-mode", Watson10.decide("enter application mode", state.copy(session = Watson10.Session.COMMAND)).action)
        assertTrue(Watson10.decide("switch to nano", state.copy(session = Watson10.Session.COMMAND)).action != "open-command")
    }

    @Test
    fun pinnedNumbersDoNotRenumber() {
        val first = ControlBook.build(
            listOf(
                ControlBook.Entry(0, "Search", "button", "k1", "id/s", "Search", 0, 0, 10, 10),
                ControlBook.Entry(0, "Play", "button", "k2", "id/p", "Play", 0, 20, 10, 30),
                ControlBook.Entry(0, "Email", "text box", "k3", "id/e", "Email", 0, 40, 10, 50)
            )
        )
        val current = listOf(first[0], first[2].copy(number = 0))
        val kept = ControlBook.keepNumbers(first, current)
        assertEquals(2, kept[1].number)
        assertTrue(kept[1].gone)
        assertEquals("Play", kept[1].name)
        val listing = ControlBook.Listing(kept)
        val tap = PhoneControl.confirmSame(listing, current, "tap 2")
        assertTrue(tap.missing)
        assertTrue(tap.reason.contains("gone") || tap.reason.contains("cannot find"))
        val disabled = first[0].copy(enabled = false)
        val disabledTap = PhoneControl.confirmSame(ControlBook.Listing(listOf(disabled)), listOf(disabled), "tap 1")
        assertTrue(disabledTap.missing)
        assertTrue(disabledTap.reason.contains("disabled"))
    }

    @Test
    fun thesaurusAndLoggingHelpers() {
        val text = File("src/main/assets/watson-1.0-thesaurus.txt").takeIf { it.exists() }?.readText()
            ?: File("app/src/main/assets/watson-1.0-thesaurus.txt").readText()
        CommandVocab.load(text)
        assertEquals("COMMAND MODE", CommandVocab.match("please start command"))
        assertEquals("TAP", CommandVocab.match("click"))
        assertEquals("SEND BRIEF", CommandVocab.match("dispatch"))
        assertEquals("[sensitive omitted]", WatsonLog.scrub("my password is hidden"))
        assertTrue(Watson10.parkedPhrase("read complex web"))
        assertTrue(Watson10.isWake("wake up Dr Watson"))
        assertTrue(Watson10.isSleep("sleep Dr Watson"))
        assertTrue(Watson10.isGoodbye("au revoir"))
    }

    @Test
    fun sendDoesNotStripWatsonFirst() {
        val waiting = Watson10.State(brief = Watson10.Brief(dictation = "roman coins", waiting = true))
        assertEquals("send", Watson10.decide("Watson over", waiting).action)
        assertEquals("send", Watson10.decide("Watson it's done", waiting).action)
        assertEquals("send", Watson10.decide("Watson now", waiting).action)
        assertEquals("send", Watson10.decide("Watson okay", waiting).action)
        assertEquals("end-dictation", Watson10.decide("finish dictation", waiting.copy(session = Watson10.Session.DICTATION)).action)
        assertEquals("end-command", Watson10.decide("finish commands", waiting.copy(session = Watson10.Session.COMMAND)).action)
    }
}
