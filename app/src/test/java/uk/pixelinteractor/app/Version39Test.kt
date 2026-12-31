package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.research.ControlBook
import uk.pixelinteractor.app.talk.ModeRouter
import uk.pixelinteractor.app.talk.PhoneControl
import uk.pixelinteractor.app.talk.TalkEntry
import uk.pixelinteractor.app.talk.Watson094
import java.io.File

class Version39Test {
    private fun extra(): Watson094 {
        val dir = File.createTempFile("w095v39", "dir").apply { delete(); mkdirs() }
        return Watson094(dir)
    }

    @Test
    fun routerTableThroughLiveEntry() {
        val free = ModeRouter.State()
        assertEquals("fallthrough", ModeRouter.route("search roman law", free).action)
        assertEquals("fallthrough", ModeRouter.route("can you find roman coins", free).action)
        assertEquals("fallthrough", ModeRouter.route("get to the bottom of roman coins", free).action)
        assertEquals("enter", ModeRouter.route("enter application mode", free).action)
        assertEquals("research curation", ModeRouter.route("curate", free).action)
        assertEquals("research internet", ModeRouter.route("try the internet", free).action)
        val app = ModeRouter.State(mode = ModeRouter.Mode.APPLICATION, listing = true, lastList = "controls")
        assertEquals("phone", ModeRouter.route("tap 2", app).action)
        assertEquals("phone", ModeRouter.route("can you find search", app).action)
        assertEquals("ask go to", ModeRouter.route("move to Grok", app).action)
        val browse = ModeRouter.State(mode = ModeRouter.Mode.BROWSING)
        assertEquals("browse", ModeRouter.route("move to level three headings", browse).action)
        assertEquals("browse", ModeRouter.route("can you find praetor", browse).action)
        val search = ModeRouter.State(mode = ModeRouter.Mode.SEARCH)
        assertEquals("search", ModeRouter.route("can you find roman coins", search).action)
        val research = ModeRouter.State(mode = ModeRouter.Mode.RESEARCH, lastList = "onward")
        assertEquals("research number", ModeRouter.route("2", research).action)
        assertEquals("refuse app", ModeRouter.route("tap 2", research).action)
        val pending = ModeRouter.State(mode = ModeRouter.Mode.APPLICATION, pendingYesNo = true)
        assertEquals("ignore number", ModeRouter.route("2", pending).action)
        assertEquals("ask", ModeRouter.route("please ask grog, sport, end all", free).action)
        assertEquals("Grok", TalkEntry.hear094(extra(), "please ask grog, sport, end all").askApp)
    }

    @Test
    fun tapUsesCurrentControlAndStoredNumber() {
        val listing = ControlBook.Listing(
            ControlBook.build(
                listOf(
                    ControlBook.Entry(0, "Search", "button", "k1", "id/s", "Search", 0, 0, 10, 10),
                    ControlBook.Entry(0, "Play", "button", "k2", "id/p", "Play", 0, 20, 10, 30),
                    ControlBook.Entry(0, "Email address", "text box", "k3", "id/e", "Email address", 0, 40, 10, 50)
                )
            )
        )
        assertEquals("Play", PhoneControl.tapTarget(listing, "tap", cursor = 1).entry!!.name)
        assertEquals("k2", PhoneControl.confirmSame(listing, listing.entries, "tap 2").entry!!.key)
        assertEquals("Email address", ControlBook.fieldTarget(listing, "email address")!!.name)
        assertEquals("Email address", ControlBook.fieldTarget(listing, "3")!!.name)
        val talk = extra()
        talk.enterMode(ModeRouter.Mode.APPLICATION)
        assertEquals(ModeRouter.Mode.APPLICATION, talk.activeMode)
        talk.leaveMode()
        assertEquals(ModeRouter.Mode.FREE, talk.activeMode)
        assertFalse(talk.listingControls)
    }

    @Test
    fun mediaLinkAndInternetEnd() {
        val talk = extra()
        talk.currentDocTitle = "A talk"
        talk.currentDocUrl = "https://www.youtube.com/watch?v=abcdefghijk"
        talk.currentDocText = "A lecture"
        talk.hear("put this in the media box")
        val item = talk.boxes.list("media").first()
        assertTrue(item.link.contains("youtube"))
        assertEquals("video", item.mediaKind)
        talk.internetSession = true
        talk.onwardLinks = listOf("One" to "https://example.org")
        talk.hear("end internet session")
        assertFalse(talk.internetSession)
        assertTrue(talk.onwardLinks.isEmpty())
        talk.folders.open("rome", "rome")
        talk.folders.add(uk.pixelinteractor.app.research.FolderStore.Item("One", "https://a", "one", "web", "now", "rome", "h", "article", "other"))
        talk.folders.add(uk.pixelinteractor.app.research.FolderStore.Item("Two", "https://b", "two", "web", "now", "rome", "h", "article", "other"))
        talk.hear("curation mode")
        assertTrue(talk.lastSpokenList.isNotEmpty())
        talk.hear("next five")
        assertTrue(talk.lastList == "curation")
    }
}
