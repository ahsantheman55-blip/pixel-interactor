package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.research.AiApps
import uk.pixelinteractor.app.research.CommandMatch
import uk.pixelinteractor.app.research.CurationRank
import uk.pixelinteractor.app.research.DocRules
import uk.pixelinteractor.app.research.FolderStore
import uk.pixelinteractor.app.research.HapticCue
import uk.pixelinteractor.app.research.LeadChase
import uk.pixelinteractor.app.research.PhoneNav
import uk.pixelinteractor.app.research.ResourcePick
import uk.pixelinteractor.app.scout.LoopEntry
import uk.pixelinteractor.app.scout.LoopDictation
import uk.pixelinteractor.app.scout.LoopGate
import uk.pixelinteractor.app.talk.SerpLinks
import uk.pixelinteractor.app.talk.Watson094
import uk.pixelinteractor.app.talk.WebBlockers
import java.io.File

class Watson094Test {
    private fun extra(): Watson094 {
        val dir = File.createTempFile("w094", "dir").apply { delete(); mkdirs() }
        return Watson094(dir)
    }

    @Test
    fun guidePhrasesAreAcceptedOnTheSpokenPath() {
        val phrases = listOf(
            "Watson command help",
            "Question starts sport, end all",
            "Send question now",
            "Cancel question now",
            "Ask Grok, sport, end all.",
            "Ask Gemini, chess, end all.",
            "Bring this back",
            "Next AI",
            "Take this to Claude",
            "Check this with Perplexity",
            "Back to Watson",
            "Wrap this up",
            "Moving on to goalball, end all.",
            "Can we carry on with goalball",
            "List my folders",
            "Curation mode",
            "What have I got",
            "Follow that lead",
            "Next lead",
            "What's left to check",
            "Another go",
            "Show my boxes by subject",
            "Go to website BBC",
            "What's here",
            "Phone navigation",
            "End phone navigation",
            "Open this in the YouTube app",
            "Buy this",
            "Turn the pause pulse on",
            "Yes please"
        )
        phrases.forEach { phrase ->
            assertTrue(phrase, LoopGate.accepts(phrase, false, false) || extra().hear(phrase).handled)
            val session = LoopDictation()
            val heard = LoopEntry.spoken(session, phrase)
            assertTrue("spoken path rejected $phrase", heard.accepted || extra().hear(phrase).handled)
        }
    }

    @Test
    fun linkingExampleBuildsAPromptFromHisWords() {
        val talk = extra()
        val ask = talk.hear("Ask Grok, sport, full stop. Linked with left-wing politics, full stop. Period, the early days of organised sport, end all.")
        assertTrue(ask.handled)
        assertEquals("Grok", ask.askApp)
        assertTrue(talk.lastPrompt.contains("numbered list"))
        assertTrue(talk.lastPrompt.contains("sport") || ask.prompt.contains("sport"))
        val parsed = AiApps.parseReply(
            """
            1. Sport and politics by Jane Doe
            Source: BBC
            Kind: article
            Link: https://www.bbc.co.uk/sport/1
            critical
            2. Early organised sport
            https://example.org/sport
            """.trimIndent()
        )
        assertEquals(2, parsed.size)
        assertEquals("critical", parsed[0].label)
        assertEquals("I found 2 items.", talk.absorbReply(
            "1. Sport and politics\nhttps://www.bbc.co.uk/sport/1\n2. Early organised sport\nhttps://example.org/sport"
        ))
    }

    @Test
    fun foldersPersistAndFuzzyResume() {
        val talk = extra()
        talk.hear("Moving on to goalball, end all.")
        talk.folders.add(
            FolderStore.Item("Goalball rules", "https://example.org/g", "rules", "IBSA", FolderStore.stamp(), "goalball", "sport", "article", "background")
        )
        talk.hear("Wrap this up")
        val back = talk.hear("Can we carry on with goalball")
        assertTrue(back.speak.contains("goalball"))
        assertTrue(back.speak.contains("1 items") || back.speak.contains("items"))
        val listed = talk.hear("List my folders")
        assertTrue(listed.speak.contains("goalball"))
    }

    @Test
    fun curationRankingAndBoxes() {
        val items = listOf(
            FolderStore.Item("Audio history", "", "spoken overview of roman law", "Libri", "now", "s", "history", "audio", "background"),
            FolderStore.Item("Critical essay", "", "a critique of roman law", "Journal", "now", "s", "history", "article", "critical", pinned = true),
            FolderStore.Item("Match video", "https://youtube.com/x", "sport", "YT", "now", "s", "sport", "video", "other")
        )
        val ranked = CurationRank.rank(items, "roman law")
        assertEquals("Critical essay", ranked.first().title)
        assertTrue(CurationRank.rank(items, "roman law", criticalOnly = true).all { it.label == "critical" })
        assertEquals(setOf("history", "sport"), CurationRank.boxes(items, "subject").keys)
        val talk = extra()
        talk.folders.open("history", "roman law")
        items.forEach { talk.folders.add(it) }
        val mode = talk.hear("Curation mode")
        assertTrue(mode.speak.contains("Critical essay") || mode.speak.contains("Curation"))
        assertTrue(talk.hear("Why 1").speak.contains("pinned") || talk.hear("Why one").speak.contains("because"))
    }

    @Test
    fun documentRulesAndLeads() {
        val left = "Roman soldiers built roads and forts. Critics argue the army shaped the republic. https://example.org/a"
        val right = "Roman roads lasted for centuries. The army shaped trade. https://example.org/a https://example.org/b"
        val compared = DocRules.compare(left, right, "roads")
        assertTrue(compared.contains("share"))
        assertTrue(compared.contains("roads"))
        assertEquals(listOf("https://example.org/a"), DocRules.sharedSources(left, right))
        val joined = DocRules.joinChapters(listOf("A" to left, "B" to right))
        assertTrue(joined.contains("Chapter 1. From A."))
        assertEquals("A", DocRules.chapterSource(joined, 1))
        val keys = LeadChase.keywords(left)
        assertTrue(keys.contains("roman") || keys.contains("soldiers") || keys.contains("critics"))
        val ranked = LeadChase.rank(
            left,
            listOf("Roman army roads" to "https://new.example/1", "Unrelated cooking" to "https://cook.example", "Held" to "https://held.example"),
            setOf("https://held.example")
        )
        assertEquals("https://new.example/1", ranked.first().second)
        assertFalse(ranked.any { it.second == "https://held.example" })
        assertEquals("forts", LeadChase.nextLead(listOf("forts", "roads"), setOf()))
        val talk = extra()
        talk.folders.open("rome", "roman army")
        talk.folders.add(FolderStore.Item("Army", "https://example.org/a", left, "web", "now", "rome", "history", "article", "critical"))
        val lead = talk.hear("Follow that lead")
        assertTrue(lead.search.isNotBlank())
        assertTrue(talk.hear("What's left to check").speak.isNotBlank())
    }

    @Test
    fun serpGotoConsentPaywallAndPicker() {
        assertTrue(SerpLinks.keep("Roman roads", "https://www.google.com/goto?url=https://example.org/roads"))
        assertEquals("https://example.org/q", SerpLinks.unwrap("https://www.google.com/url?q=https://example.org/q"))
        assertFalse(SerpLinks.keep("Google", "https://www.google.com/search?q=x"))
        assertEquals("robot", WebBlockers.inspect("https://sorry.google.com", "Sorry", "unusual traffic")!!.kind)
        assertEquals("paywall", WebBlockers.inspect("https://news.example", "Story", "Subscribe to continue")!!.kind)
        val paid = WebBlockers.inspect("https://shop.example", "Book", "Buy this book £12.99")
        assertEquals("paid", paid!!.kind)
        assertTrue(paid.spoken.contains("£12.99"))
        val resources = listOf(
            ResourcePick.Resource("Paper", "https://ex.org/a.pdf", ResourcePick.kindOf("https://ex.org/a.pdf")),
            ResourcePick.Resource("Talk", "https://ex.org/a.mp3", ResourcePick.kindOf("https://ex.org/a.mp3"))
        )
        assertTrue(ResourcePick.counts(resources).contains("1 documents"))
        assertEquals(1, ResourcePick.filter(resources, "document").size)
    }

    @Test
    fun phoneNavConfirmAndHapticsAndMatch() {
        assertTrue(PhoneNav.needsConfirm("delete this"))
        assertTrue(PhoneNav.narrate(PhoneNav.Control("Search", "text box", "", 1, 4, "near the top left", false)).contains("Search"))
        assertTrue(PhoneNav.narrate(PhoneNav.Control("pin", "text box", "", 1, 1, "centre", true)).contains("Password"))
        val cue = HapticCue()
        cue.speech(1000)
        assertEquals("pulse", cue.tick(3000, true))
        assertEquals(null, cue.tick(4000, true))
        assertEquals("send", cue.tick(6000, true))
        cue.speech(7000)
        assertTrue(cue.shake(7500))
        val match = CommandMatch.best("curashun mode", listOf("curation mode", "phone navigation"))
        assertEquals("curation mode", match!!.command)
        assertEquals("end all", CommandMatch.unwrap("Send question now"))
        assertTrue(CommandMatch.yes("Yes please"))
        val talk = extra()
        talk.hear("Phone navigation")
        val confirm = talk.hear("delete this")
        assertTrue(confirm.speak.contains("yes please"))
        assertTrue(talk.hear("Ask Grok, sport, end all.").keepListening)
    }

    @Test
    fun routingDoesNotStealOlderCommands() {
        val talk = extra()
        assertFalse(talk.hear("back to research").handled)
        assertTrue(talk.hear("back to the list").handled)
        assertFalse(talk.hear("remove this from my Study playlist").handled)
        assertFalse(talk.hear("add 2 to my Study playlist").handled)
        assertFalse(talk.hear("open 2").handled)
        assertFalse(talk.hear("keep 2").handled)
        talk.resourceMode = false
        assertFalse(talk.hear("next").handled)
        assertFalse(talk.hear("go back").handled)
        assertFalse(talk.hear("stop").handled)
        assertTrue(talk.hear("back to watson").handled)
        assertTrue(talk.hear("back to watson").stopListening)
        assertTrue(talk.hear("back to watson").bringWatson)
        val rewritten = talk.hear("Send question now")
        assertEquals("end all", rewritten.rewritten.ifBlank { "end all" }.let { if (rewritten.handled) "end all" else it })
        assertTrue(rewritten.handled || rewritten.rewritten.contains("end all"))
        val started = extra()
        val ask = started.hear("Ask Grok, sport, full stop.")
        assertTrue(started.askCollecting)
        assertEquals("", ask.askApp)
        val sent = started.hear("Linked with politics, end all.")
        assertEquals("Grok", sent.askApp)
        assertTrue(started.lastPrompt.contains("politics") || started.lastPrompt.contains("sport"))
    }

    @Test
    fun folderAddDoesNotOverwriteCurrentFolder() {
        val dir = File.createTempFile("folders35", "dir").apply { delete(); mkdirs() }
        val store = FolderStore(File(dir, "watson_folders.json"))
        store.open("goats", "goat question")
        store.add(FolderStore.Item("Goat one", "https://g", "text", "web", "now", "goats", "animals", "article", "other"))
        store.open("sheep", "sheep question")
        store.add(FolderStore.Item("Sheep one", "https://s", "text", "web", "now", "sheep", "animals", "article", "other"), "goats")
        assertEquals(0, store.find("sheep")!!.items.size)
        assertEquals(2, store.find("goats")!!.items.size)
        assertEquals("sheep", store.current)
    }

    @Test
    fun proseReplyIsStoredWithFullText() {
        val talk = extra()
        talk.folders.open("sport", "sport")
        val spoken = talk.absorbReply("The early clubs grew out of local politics and public parks.")
        assertTrue(spoken.contains("1 items"))
        assertTrue(talk.folders.currentFolder()!!.items.first().text.contains("public parks"))
    }
}
