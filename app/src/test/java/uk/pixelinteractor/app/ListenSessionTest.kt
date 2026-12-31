package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.scout.ListenSessionBook
import uk.pixelinteractor.app.scout.ListenSessionDriver
import uk.pixelinteractor.app.talk.DayResearch
import uk.pixelinteractor.app.talk.TalkNotes
import java.io.File

class ListenSessionTest {
    @Test
    fun speechCycleReturnsToListeningAndDeliversNextCommand() {
        val driver = ListenSessionDriver()
        driver.foreground(1000)
        assertTrue(driver.book.listening)
        assertTrue(driver.book.isLive(driver.book.listenerGeneration, driver.machine.generation))
        driver.speaking(true, 2000)
        assertFalse(driver.machine.interruptListen)
        assertFalse(driver.book.listening)
        driver.speaking(false, 3000)
        driver.tick(5100)
        assertFalse(driver.machine.interruptListen)
        assertTrue(driver.book.listening)
        assertTrue(driver.book.isLive(driver.book.listenerGeneration, driver.machine.generation))
        assertTrue(driver.hear("stop", 4000))
        assertEquals("stop", driver.delivered.last())
    }

    @Test
    fun repeatedSpeechStartsDoNotStrandTheListener() {
        val driver = ListenSessionDriver()
        driver.foreground(1000)
        driver.speaking(true, 2000, readingDocument = true)
        val first = driver.machine.generation
        driver.speaking(true, 2100, readingDocument = true)
        assertTrue(driver.machine.generation > first)
        assertTrue(driver.book.listening)
        assertTrue(driver.book.isLive(driver.book.listenerGeneration, driver.machine.generation))
        assertFalse(driver.book.isStale(driver.machine.generation))
    }

    @Test
    fun interruptDuringSpeechIsDelivered() {
        val driver = ListenSessionDriver()
        driver.foreground(1000)
        driver.speaking(true, 2000, readingDocument = true)
        assertTrue(driver.hear("pause reading", 2200))
        assertEquals("pause reading", driver.delivered.last())
    }

    @Test
    fun pendingThenSpeechStillRecoversListening() {
        val driver = ListenSessionDriver()
        driver.foreground(1000)
        driver.pending(true, 1500)
        assertFalse(driver.book.listening)
        driver.pending(false, 1800)
        driver.speaking(true, 2000)
        assertFalse(driver.book.listening)
        driver.speaking(false, 2800)
        driver.tick(4900)
        assertTrue(driver.book.listening)
        assertTrue(driver.hear("help", 3600))
        assertEquals("help", driver.delivered.last())
    }

    @Test
    fun staleListenerSafetyNetResetsListening() {
        val book = ListenSessionBook()
        book.markStarted(1)
        assertTrue(book.isStale(2))
        assertTrue(book.resetIfStale(2))
        assertFalse(book.listening)
        assertFalse(book.isLive(1, 2))
    }

    @Test
    fun notesAppearOnceInTodaysResearch() {
        val dir = File.createTempFile("day32", "dir").apply { delete(); mkdirs() }
        val notes = TalkNotes(File(dir, "watson_notes.txt"))
        val day = DayResearch(dir)
        notes.add("Roman army", "https://example.org", "the praetor judged cases")
        day.add("note", "Roman army", "the praetor judged cases", "https://example.org")
        val text = day.gather(notes).readText()
        assertEquals(1, Regex("praetor judged cases").findAll(text).count())
    }

    @Test
    fun pendingDictationWordsReachTheBufferThroughTheFilter() {
        val driver = ListenSessionDriver()
        driver.foreground(1000)
        driver.machine.setDictating(true)
        driver.hear("roman military engineering", 1200)
        driver.speaking(true, 2000, readingDocument = true)
        assertTrue(driver.delivered.contains("roman military engineering"))
        assertEquals(
            "roman military engineering",
            uk.pixelinteractor.app.scout.ListenFilter.accept(
                "roman military engineering",
                interruptListen = true,
                lastSpoken = "Searching for Rome.",
                command = true,
                overlappedTalkBack = false,
                dictationCommit = true
            )
        )
        assertEquals(
            null,
            uk.pixelinteractor.app.scout.ListenFilter.accept(
                "roman military engineering",
                interruptListen = true,
                lastSpoken = "Searching for Rome.",
                command = true,
                overlappedTalkBack = false
            )
        )
    }

    @Test
    fun interruptModeDoesNotLeakSpeechIntoTheBuffer() {
        val driver = ListenSessionDriver()
        driver.foreground(1000)
        driver.machine.setDictating(true)
        driver.speaking(true, 2000, readingDocument = true)
        driver.hear("Opened the camp. The walls were high.", 2100)
        driver.partial("the walls were high", 2150)
        assertFalse(driver.delivered.any { it.contains("walls") })
        driver.partial("stop", 2200)
        assertTrue(driver.delivered.contains("stop"))
        driver.speaking(false, 3000)
        driver.tick(5100)
        driver.machine.setDictating(true)
        assertTrue(driver.hear("end all", 5200))
        assertFalse(driver.delivered.any { it.contains("walls") })
        driver.silenceError(5300)
        driver.tick(7400)
        assertTrue(driver.machine.canStart(7400))
        assertTrue(driver.book.listening)
    }

    @Test
    fun gatherUsesOnlyTodaysLog() {
        val dir = File.createTempFile("day33", "dir").apply { delete(); mkdirs() }
        val notes = TalkNotes(File(dir, "watson_notes.txt"))
        val day = DayResearch(dir)
        notes.add("Old topic", "https://old.example", "note from an earlier day")
        notes.add("Roman army", "https://example.org/camps", "Line one of the camp.\nLine two stays intact.")
        day.add("question", "Roman army", "military engineering")
        day.add("note", "Roman army", "the praetor judged cases\nand wrote them down", "https://example.org")
        day.add("page", "Roman army", "Line one of the camp.\nLine two stays intact.", "https://example.org/camps")
        val text = day.gather(notes).readText()
        assertTrue(text.contains("military engineering"))
        assertTrue(text.contains("the praetor judged cases and wrote them down"))
        assertTrue(text.contains("Line two stays intact."))
        assertFalse(text.contains("note from an earlier day"))
        assertEquals(1, Regex("Line two stays intact.").findAll(text).count())
        assertEquals(1, Regex("praetor judged cases").findAll(text).count())
    }
}
