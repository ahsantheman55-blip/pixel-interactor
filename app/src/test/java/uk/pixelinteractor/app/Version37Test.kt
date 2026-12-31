package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.research.BoxStore
import uk.pixelinteractor.app.research.ControlList
import uk.pixelinteractor.app.scout.LoopClean
import uk.pixelinteractor.app.scout.ScoutEngines
import uk.pixelinteractor.app.talk.AskRoute
import uk.pixelinteractor.app.talk.MojeekFilter
import uk.pixelinteractor.app.talk.SearchFix
import uk.pixelinteractor.app.talk.TalkEntry
import uk.pixelinteractor.app.talk.Watson094
import java.io.File

class Version37Test {
    private fun extra(): Watson094 {
        val dir = File.createTempFile("w095", "dir").apply { delete(); mkdirs() }
        return Watson094(dir)
    }

    @Test
    fun misheardAskGrokGoesToGrokNotSearch() {
        listOf(
            "ask Grok",
            "please ask Grok, sport, end all",
            "can you ask grog about sport, end all",
            "Watson ask grock, end all",
            "ask croc, chess, end all",
            "ask groc",
            "ask grokk",
            "ask croak",
            "ask rock, history, end all",
            "Question starts ask Grok, sport, end all"
        ).forEach { phrase ->
            val talk = extra()
            val heard = TalkEntry.hear094(talk, phrase)
            assertTrue("$phrase handled=${heard.handled} speak=${heard.speak} rewritten=${heard.rewritten}", heard.handled)
            assertTrue("$phrase askApp=${heard.askApp} collecting=${talk.askCollecting}", heard.askApp == "Grok" || talk.askCollecting)
            assertFalse(heard.openUrl.contains("google.com/search"))
        }
        assertEquals("ask Grok", AskRoute.rewrite("please ask grog"))
        assertEquals("ask Grok", LoopClean.pickAlternative(listOf("ask google", "ask Grok")))
        assertTrue(AskRoute.isAsk("Question starts ask Grok"))
        val gemini = TalkEntry.hear094(extra(), "please ask gemeni, maps, end all")
        assertEquals("Gemini", gemini.askApp)
    }

    @Test
    fun emptySearchDiagnosisAndFallback() {
        assertEquals("roman army", SearchFix.cleanQuery("roman *** army??"))
        assertEquals("captcha", SearchFix.diagnose("unusual traffic captcha", "roman army").kind)
        assertEquals("consent", SearchFix.diagnose("Before you continue Accept all", "roman army").kind)
        assertTrue(SearchFix.consentLabel("Accept all"))
        assertTrue(SearchFix.consentLabel("I agree"))
        assertEquals(listOf("Google", "Mojeek", "OpenAlex", "Brave", "DuckDuckGo", "Bing"), ScoutEngines.defaultOrder)
        assertFalse(MojeekFilter.keep("Mojeek", "https://www.mojeek.com/about"))
        assertFalse(MojeekFilter.keep("News", "https://www.mojeek.com/news"))
        assertTrue(MojeekFilter.keep("Roman roads", "https://example.org/roads"))
        val kept = MojeekFilter.filter(
            listOf("Mojeek news" to "https://www.mojeek.com/news", "Roman roads" to "https://example.org/roads")
        )
        assertEquals(1, kept.size)
    }

    @Test
    fun controlBatchingFieldNamesAndBoxes() {
        val controls = ControlList.dedupe(
            (1..10).map { ControlList.Control(it, "Item $it", "button") } + ControlList.Control(11, "Item 1", "button")
        )
        assertEquals(10, controls.size)
        val listing = ControlList.Listing(controls, 0, true)
        val first = ControlList.batch(listing).second
        assertTrue(first.contains("1. Item 1"))
        assertTrue(first.contains("8. Item 8"))
        val second = ControlList.batch(ControlList.nextBatch(listing)).second
        assertTrue(second.contains("9. Item 9"))
        assertEquals("Search", ControlList.fieldName("", "Search", "", "", "", "id/search_box"))
        assertEquals("Email", ControlList.fieldName("", "", "", "Email", "nearby", "id/x"))
        val talk = extra()
        talk.currentDocTitle = "Club page"
        talk.currentDocText = "Call the club on 020 7946 0991 for tickets."
        val found = talk.hear("phone number")
        assertTrue(found.speak.contains("020"))
        talk.hear("yes please")
        assertTrue(talk.boxes.list("contacts").any { it.title.contains("020") })
        talk.currentDocTitle = "A paper"
        talk.currentDocText = "A questionable blog post."
        assertTrue(talk.hear("add this to the working box").speak.contains("working box"))
        assertTrue(talk.hear("list the working box").speak.contains("A paper"))
        assertTrue(talk.hear("example wordings").speak.contains("media box"))
        assertTrue(talk.hear("try the internet roman army").handled)
        assertTrue(talk.hear("curate").speak.contains("Curation"))
        assertNotNull(BoxStore.phoneNumber("ring 020 7946 0991 now"))
        talk.folders.open("rome", "roman army")
        talk.folders.add(uk.pixelinteractor.app.research.FolderStore.Item("One", "https://a", "one", "web", "now", "rome", "h", "article", "other"))
        talk.folders.add(uk.pixelinteractor.app.research.FolderStore.Item("Two", "https://b", "two", "web", "now", "rome", "h", "article", "other"))
        talk.hear("What have I got")
        val lead = talk.hear("Follow lead 2")
        assertTrue(lead.search.contains("two") || lead.handled)
        val removed = talk.hear("Remove 1")
        assertTrue(removed.speak.contains("One") || removed.speak.contains("Removed"))
    }
}
