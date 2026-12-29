package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.research.ControlBook
import uk.pixelinteractor.app.talk.AskRoute
import uk.pixelinteractor.app.talk.BulletSplit
import uk.pixelinteractor.app.talk.MoveTo
import uk.pixelinteractor.app.talk.PhoneControl
import uk.pixelinteractor.app.talk.SearchFix
import uk.pixelinteractor.app.talk.TalkEntry
import uk.pixelinteractor.app.talk.Watson094
import java.io.File

class Version38Test {
    private fun extra(): Watson094 {
        val dir = File.createTempFile("w095v38", "dir").apply { delete(); mkdirs() }
        return Watson094(dir)
    }

    private fun entry(number: Int, name: String, key: String) = ControlBook.Entry(
        number, name, "button", key, "id/$name", name, number * 10, 20, number * 10 + 8, 40
    )

    @Test
    fun spokenNumberTapsTheSameListedControl() {
        val listing = ControlBook.Listing(
            ControlBook.build(
                listOf(
                    entry(0, "Search", "k1"),
                    entry(0, "Play", "k2"),
                    entry(0, "Send", "k3")
                )
            )
        )
        val spoken = ControlBook.speakBatch(listing)
        assertTrue(spoken.contains("2. Play"))
        val tap = PhoneControl.tapTarget(listing, "tap 2")
        assertEquals(2, tap.spokenNumber)
        assertEquals("Play", tap.entry!!.name)
        assertEquals("k2", tap.entry!!.key)
        val current = listing.entries
        val confirmed = PhoneControl.confirmSame(listing, current, "tap 2")
        assertEquals(tap.entry!!.key, confirmed.entry!!.key)
        val gone = PhoneControl.confirmSame(listing, current.filter { it.key != "k2" }, "tap 2")
        assertTrue(gone.missing)
        assertTrue(gone.reason.contains("will not tap"))
        assertEquals("Send", PhoneControl.tapTarget(listing, "tap send").entry!!.name)
    }

    @Test
    fun askRewriteDoesNotChangeOrdinarySearch() {
        assertEquals("search roman law", TalkEntry.prepare("search roman law").rewritten)
        assertEquals("now search roman law", TalkEntry.prepare("now search roman law").cleaned)
        assertFalse(AskRoute.looksLikeAsk("search grog shops"))
        val ask = TalkEntry.hear094(extra(), "please ask grog, sport, end all")
        assertEquals("Grok", ask.askApp)
        assertEquals("1. sport\n2. politics", BulletSplit.numbered("bullet point one sport bullet point two politics"))
        assertEquals("app", MoveTo.parse("move to Grok")!!.kind)
        assertNull(MoveTo.parse("switch to Grok"))
        assertEquals("garbled", SearchFix.diagnose("results", "roman army", "cooking").kind)
    }

    @Test
    fun lastSpokenListAndMediaFields() {
        val talk = extra()
        talk.folders.open("rome", "roman army")
        talk.folders.add(uk.pixelinteractor.app.research.FolderStore.Item("One", "https://a", "one", "web", "now", "rome", "h", "article", "other"))
        talk.folders.add(uk.pixelinteractor.app.research.FolderStore.Item("Two", "https://b", "two", "web", "now", "rome", "h", "article", "other"))
        talk.rememberSpoken(talk.folders.currentFolder()!!.items)
        assertTrue(talk.hear("Follow lead 2").handled)
        talk.currentDocTitle = "A talk"
        talk.currentDocText = "A useful lecture"
        talk.hear("put this in the media box")
        val item = talk.boxes.list("media").first()
        assertTrue(item.source.isNotBlank())
        assertTrue(item.topic.isNotBlank())
        assertTrue(item.why.contains("media box"))
        talk.hear("phone navigation")
        talk.hear("end phone navigation")
        assertFalse(talk.listingControls)
        assertNotNull(YouTubeChannel())
    }

    private fun YouTubeChannel() = uk.pixelinteractor.app.youtube.YouTubeLinks.channelUrl("https://www.youtube.com/@history")
}
