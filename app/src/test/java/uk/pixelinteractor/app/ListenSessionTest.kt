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
        assertTrue(driver.machine.interruptListen)
        assertTrue(driver.book.listening)
        assertTrue(driver.book.isLive(driver.book.listenerGeneration, driver.machine.generation))
        driver.speaking(false, 3000)
        driver.tick(3700)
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
        driver.speaking(true, 2000)
        val first = driver.machine.generation
        driver.speaking(true, 2100)
        assertTrue(driver.machine.generation > first)
        assertTrue(driver.book.listening)
        assertTrue(driver.book.isLive(driver.book.listenerGeneration, driver.machine.generation))
        assertFalse(driver.book.isStale(driver.machine.generation))
    }

    @Test
    fun interruptDuringSpeechIsDelivered() {
        val driver = ListenSessionDriver()
        driver.foreground(1000)
        driver.speaking(true, 2000)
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
        assertTrue(driver.book.listening)
        assertTrue(driver.book.isLive(driver.book.listenerGeneration, driver.machine.generation))
        driver.speaking(false, 2800)
        driver.tick(3500)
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
}
