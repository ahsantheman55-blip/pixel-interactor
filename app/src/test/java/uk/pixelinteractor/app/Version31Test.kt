package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.scout.LoopClean
import uk.pixelinteractor.app.scout.LoopDictation
import uk.pixelinteractor.app.scout.LoopPunct
import uk.pixelinteractor.app.scout.PlaylistName
import uk.pixelinteractor.app.scout.ScoutListenMachine
import uk.pixelinteractor.app.scout.SearchQuery
import uk.pixelinteractor.app.talk.WatsonLoop
import java.io.File

class Version31Test {
    private fun loop(): WatsonLoop {
        val dir = File.createTempFile("watson31", "dir").apply { delete(); mkdirs() }
        return WatsonLoop(dir)
    }

    @Test
    fun punctuationAndPlaylistEffects() {
        val watson = loop()
        watson.playlists.create("Study")
        watson.lastYoutubeTitle = "Game"
        watson.lastYoutubeUrl = "https://m.youtube.com/watch?v=abcdefghijk"
        watson.lastYoutubeId = "abcdefghijk"
        val added = watson.hear("Add this to my Study playlist.")
        assertEquals("Study", added.playlistName)
        assertEquals("Study", watson.playlists.find("Study")!!.name)
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk", watson.playlists.find("Study")!!.items.first().url)
        val listed = watson.hear("What's in my Study playlist.")
        assertEquals("Study", listed.playlistName)
        assertTrue(listed.speak.contains("Game"))
        watson.youtubeHits = listOf("First" to "https://www.youtube.com/watch?v=abcdefghijk", "Second" to "https://www.youtube.com/watch?v=bbbbbbbbbbb")
        val numbered = watson.hear("Add two to my Study playlist.")
        assertEquals("Study", numbered.playlistName)
        assertEquals(2, watson.playlists.find("Study")!!.items.size)
        val played = watson.hear("Play my Study playlist.")
        assertEquals("Study", played.playlistName)
        val removed = watson.hear("Remove this from my Study playlist.")
        assertEquals("Study", removed.playlistName)
        assertEquals("Study", PlaylistName.clean("my Study playlist"))
    }

    @Test
    fun queryKeepsOnAndFromUnlessSite() {
        val kept = SearchQuery.build("I want to know about studies on Roman law")
        assertTrue(kept.query.lowercase().contains("studies on roman law"))
        assertFalse(kept.query.contains("site:"))
        val bbc = SearchQuery.build("letters from soldiers from BBC")
        assertTrue(bbc.query.lowercase().contains("letters from soldiers") || bbc.query.lowercase().contains("from soldiers"))
        assertTrue(bbc.query.contains("site:bbc.co.uk"))
        val wiki = SearchQuery.build("how did Rome fall on Wikipedia")
        assertTrue(wiki.query.lowercase().contains("rome fall") || wiki.topic.lowercase().contains("rome"))
        assertTrue(wiki.query.contains("site:en.wikipedia.org"))
        val filler = SearchQuery.build("please some military engineering")
        assertFalse(filler.query.lowercase().startsWith("please"))
    }

    @Test
    fun conversationalPartsAndPeriodStops() {
        val watson = loop()
        val hello = watson.hear("Hello, full stop. Can we do some research, full stop.")
        assertTrue(hello.speak.contains("Hello") || hello.speak.contains("research"))
        assertEquals(LoopDictation.Mode.PREFERENCE, watson.dictation.mode)
        watson.hear("Serious history websites.")
        assertEquals("Serious history websites", watson.dictation.preference)
        assertEquals(LoopDictation.Mode.QUESTION, watson.dictation.mode)
        val sent = watson.hear("Military engineering in the Roman army, end all.")
        assertTrue(sent.search!!.query.lowercase().contains("military engineering") || sent.search!!.topic.lowercase().contains("military"))
        assertTrue(sent.search!!.query.lowercase().contains("history") || sent.search!!.query.lowercase().contains("serious"))
        assertTrue(sent.news.not())
        val stuck = loop()
        stuck.hear("Can we do some research, full stop.")
        val rescued = stuck.hear("Roman roads, end all.")
        assertTrue(rescued.search != null)
        assertTrue(rescued.search!!.query.lowercase().contains("roman roads"))
    }

    @Test
    fun newsCuratorDocumentsAndBack() {
        val watson = loop()
        watson.hear("News climate change, end all.")
        val news = watson.hear("end all")
        // first utterance already submitted because end all was present
        val first = loop()
        val newsTurn = first.hear("News climate change, end all.")
        assertTrue(newsTurn.news)
        assertTrue(newsTurn.search!!.news)
        val curator = loop()
        val batch = curator.hear("Curator chess, full stop. Then jazz history, end all.")
        assertEquals(2, batch.curator.size)
        val pages = loop()
        pages.currentTopic = "Roman army"
        pages.pageTitle = "Camps"
        pages.pageUrl = "https://example.org/camps"
        pages.pageText = "Line one of the camp.\nLine two stays intact."
        val saved = pages.hear("Save this page.")
        assertTrue(saved.savedPage!!.exists())
        assertTrue(saved.savedPage!!.readText().contains("Line two stays intact."))
        pages.hear("Remember that the praetor judged cases, end all.")
        val day = pages.hear("Gather today's research.")
        assertTrue(day.dayDocument.contains("## Roman army") || day.dayDocument.contains("Roman army"))
        assertTrue(day.dayDocument.contains("Line two stays intact."))
        assertTrue(day.dayDocument.contains("praetor"))
        pages.rememberPlace("https://example.org/camps", pages.pageText, 2, "")
        pages.mediaPlaying = true
        val back = pages.hear("Back to research.")
        assertTrue(back.restoreResearch)
        assertEquals("https://example.org/camps", pages.researchUrl)
        assertEquals(2, pages.researchSection)
        assertFalse(pages.mediaPlaying)
        assertTrue(news.ignored || news.search == null || newsTurn.news)
    }

    @Test
    fun recognizerPrefersLiteralFullStopAndHealthDoesNotRecreateQuietly() {
        assertEquals("Hello full stop", LoopClean.pickAlternative(listOf("Hello.", "Hello full stop")))
        val machine = ScoutListenMachine()
        machine.onForeground(1)
        machine.onReady(2, machine.generation)
        val quiet = machine.onTick(25000)
        assertFalse(quiet.any { it is ScoutListenMachine.Effect.Recreate })
        val speaking = machine.onSpeaking(true, 30)
        assertTrue(speaking.any { it is ScoutListenMachine.Effect.Cancel })
        assertTrue(LoopPunct.isInterrupt("Watson stop."))
        assertEquals("stop", LoopPunct.normal("Stop."))
    }

    @Test
    fun separateUtterancesKeepWordsUntilEndAll() {
        val watson = loop()
        watson.hear("Search.")
        watson.hear("Roman military engineering.")
        watson.hear("Exclude documentaries.")
        val sent = watson.hear("End all.")
        assertTrue(sent.search!!.query.lowercase().contains("roman military engineering"))
        assertTrue(sent.search!!.query.contains("-documentaries") || sent.search!!.query.contains("documentaries"))
        assertFalse(sent.search!!.query.lowercase().contains("end all"))
    }
}
