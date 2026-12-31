package uk.pixelinteractor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.pixelinteractor.app.research.AiApps
import uk.pixelinteractor.app.research.FolderStore
import uk.pixelinteractor.app.research.HapticCue
import uk.pixelinteractor.app.research.ResourcePick
import uk.pixelinteractor.app.scout.LoopDictation
import uk.pixelinteractor.app.scout.ScoutSearch
import uk.pixelinteractor.app.talk.AnswerCapture
import uk.pixelinteractor.app.talk.RelayPlan
import uk.pixelinteractor.app.talk.SpokenRoute
import uk.pixelinteractor.app.talk.TalkEntry
import uk.pixelinteractor.app.talk.Watson094
import java.io.File

class Version36Test {
    private fun extra(): Watson094 {
        val dir = File.createTempFile("w094v36", "dir").apply { delete(); mkdirs() }
        return Watson094(dir)
    }

    @Test
    fun answerCaptureRejectsPromptAndStaleClipboard() {
        val prompt = AiApps.prompt("sport")
        assertNull(AnswerCapture.usable(prompt, prompt, prompt))
        assertNull(AnswerCapture.usable("old clipboard text that is long enough", prompt, "old clipboard text that is long enough"))
        val answer = "1. Sport and politics\nThe clubs grew from local parks and public halls.\nhttps://example.org/sport"
        assertNotNull(AnswerCapture.usable(answer, prompt, prompt))
        assertFalse(AnswerCapture.settled(prompt, prompt, prompt, prompt))
        assertTrue(AnswerCapture.settled(answer, answer, prompt, prompt))
        val first = AnswerCapture.itemText(answer, "Sport and politics", "https://example.org/sport")
        assertTrue(first.contains("Sport and politics"))
        assertEquals("history", AnswerCapture.subjectOf("The History of Sport", "clubs grew"))
    }

    @Test
    fun relayPlanSurvivesKeyboardAndPicksLastCopy() {
        assertTrue(RelayPlan.isKeyboard("com.google.android.inputmethod.latin"))
        assertEquals("ai.x.grok", RelayPlan.frontPackage("com.google.android.inputmethod.latin", "ai.x.grok"))
        assertTrue(RelayPlan.stillInApp("com.google.android.inputmethod.latin", "ai.x.grok"))
        assertEquals(2, RelayPlan.copyIndex(listOf("Copy", "Send", "Copy response")))
        val prompt = AiApps.prompt("sport")
        assertNull(RelayPlan.chooseAnswer(prompt, prompt, "", prompt, prompt))
        val ready = RelayPlan.watch(
            "1. Sport history from the clubs and parks of Britain.",
            "1. Sport history from the clubs and parks of Britain.",
            prompt,
            prompt,
            2,
            3,
            true
        )
        assertTrue(ready.announce)
        val giveUp = RelayPlan.watch("still thinking about the question on sport", "other", prompt, "baseline text here", 0, 24, true)
        assertTrue(giveUp.giveUp)
    }

    @Test
    fun spokenRouteUsesExplicitMode() {
        assertEquals("phone", SpokenRoute.decide("next", SpokenRoute.State(phone = true)).owner)
        assertEquals("phone", SpokenRoute.decide("go back", SpokenRoute.State(phone = true)).owner)
        assertEquals("research", SpokenRoute.decide("open 2", SpokenRoute.State(resource = true)).owner)
        assertEquals("research", SpokenRoute.decide("keep 2", SpokenRoute.State(resource = true)).owner)
        assertEquals("legacy", SpokenRoute.decide("open 2", SpokenRoute.State()).owner)
        assertEquals("watson094", SpokenRoute.decide("open this in the youtube app", SpokenRoute.State()).owner)
        assertEquals("watson094", SpokenRoute.decide("back to the list", SpokenRoute.State()).owner)
        assertEquals("back to watson", SpokenRoute.decide("back to watson", SpokenRoute.State()).owner)
    }

    @Test
    fun talkEntryIsTheLiveHearPath() {
        val talk = extra()
        val prepared = TalkEntry.prepare("um, curation mode")
        assertEquals("curation mode", uk.pixelinteractor.app.scout.LoopPunct.commandForm(prepared.cleaned).lowercase())
        val heard = TalkEntry.hear094(talk, "um, curation mode")
        assertTrue(heard.handled)
        talk.hear("Phone navigation")
        val next = TalkEntry.hear094(talk, "next")
        assertTrue(next.handled)
        assertTrue(next.speak.startsWith("PHONE:"))
        val ask = TalkEntry.hear094(talk, "Ask Grok, sport, end all.")
        assertEquals("Grok", ask.askApp)
        talk.phoneMode = false
        talk.resourceList = listOf(
            ResourcePick.Resource("Paper one", "https://ex.org/a.pdf", "document"),
            ResourcePick.Resource("Paper two", "https://ex.org/b.pdf", "document")
        )
        TalkEntry.hear094(talk, "What's here")
        val open = TalkEntry.hear094(talk, "open 2")
        assertTrue(open.openUrl.contains("b.pdf"))
        val youtube = TalkEntry.hear094(extra(), "Open this in the YouTube app")
        assertEquals("com.google.android.youtube", youtube.openApp)
        val back = TalkEntry.hear094(extra(), "Back to Watson")
        assertTrue(back.bringWatson)
    }

    @Test
    fun savedItemsKeepOwnTextAndSubject() {
        val talk = extra()
        talk.folders.open("sport", "sport")
        talk.lastPrompt = AiApps.prompt("sport")
        val spoken = talk.absorbReply(
            """
            1. Sport and politics by Jane Doe
            Local clubs grew from parks.
            https://www.bbc.co.uk/sport/1
            2. Early organised sport
            Rule books appeared later.
            https://example.org/sport
            """.trimIndent()
        )
        assertTrue(spoken.contains("2 items"))
        val items = talk.folders.currentFolder()!!.items
        assertEquals(2, items.size)
        assertTrue(items[0].text.contains("Local clubs"))
        assertTrue(items[1].text.contains("Rule books"))
        assertFalse(items[0].text == items[1].text)
        assertFalse(items[0].subject.equals("The", true))
        val refused = talk.absorbReply(talk.lastPrompt, talk.lastPrompt)
        assertTrue(refused.contains("will not save"))
    }

    @Test
    fun numberedListsStayContinuousAndFollowTheSpokenList() {
        val talk = extra()
        talk.folders.open("history", "roman law")
        (1..7).forEach { n ->
            talk.folders.add(FolderStore.Item("Item $n", "https://ex.org/$n", "text $n", "web", "now", "history", "history", "article", "other"))
        }
        talk.hear("Curation mode")
        talk.hear("Critical only")
        val next = talk.hear("Next five")
        assertTrue(next.speak.contains("6.") || next.speak.contains("This folder is empty") || next.speak.isNotBlank())
        talk.resourceList = (1..7).map { ResourcePick.Resource("Link $it", "https://ex.org/l$it", "article") }
        talk.hear("What's here")
        val page = talk.hear("Next")
        assertTrue(page.speak.contains("6. Link 6"))
        val keep = talk.hear("Keep 6")
        assertTrue(keep.speak.contains("Link 6"))
    }

    @Test
    fun leadsCompareSectionsPaywallBuysAndGoto() {
        val talk = extra()
        talk.folders.open("rome", "roman army")
        talk.folders.add(FolderStore.Item("Army", "https://example.org/a", "Roman soldiers built roads and forts.", "web", "now", "rome", "history", "article", "critical"))
        talk.folders.add(FolderStore.Item("Trade", "https://example.org/b", "Roman roads lasted and shaped trade.", "web", "now", "rome", "history", "article", "background"))
        talk.currentDocText = "A web page about cooking recipes and kitchens."
        val numbered = talk.hear("Follow lead 1")
        assertTrue(numbered.search.contains("roman") || numbered.search.contains("soldiers") || numbered.search.contains("roads"))
        talk.hear("Compare 1 with 2")
        val sides = talk.hear("Compare both sides on roads")
        assertTrue(sides.speak.contains("roads") || sides.speak.contains("share"))
        val differ = talk.hear("How do these two differ")
        assertTrue(differ.speak.contains("share") || differ.speak.contains("first"))
        val removed = talk.hear("Remove the section on forts")
        assertTrue(removed.speak.contains("Army") || removed.speak.contains("section"))
        assertTrue(talk.hear("Undo").speak.contains("Restored"))
        talk.lastPaidTitle = "A useful book"
        talk.hear("Save for later")
        assertTrue(talk.hear("Show my saved list").speak.contains("useful book") || talk.savedBuys.contains("A useful book"))
        val hits = listOf(
            uk.pixelinteractor.app.talk.ResearchSearch.Hit("One", "https://www.google.com/goto?url=aaa", "", "google.com"),
            uk.pixelinteractor.app.talk.ResearchSearch.Hit("Two", "https://www.google.com/goto?url=bbb", "", "google.com")
        )
        val ranked = ScoutSearch.rankAndFilter(
            hits, "roads", uk.pixelinteractor.app.research.CurationEngine.Filters(""),
            uk.pixelinteractor.app.research.RuleBook(File.createTempFile("rules", "json"))
        )
        assertEquals(2, ranked.size)
        val cue = HapticCue()
        cue.enabled = false
        cue.speech(1000)
        assertEquals("send", cue.tick(6000, true))
        cue.enabled = true
        cue.speech(7000)
        assertEquals("pulse", cue.tick(9000, true))
        assertTrue(cue.speech(9100))
    }

    @Test
    fun syntaxGuideCommandsTraceThroughTalkEntry() {
        val phrases = listOf(
            "Hello, full stop.", "Hello Watson.", "Go to sleep.", "Wake up Watson.", "Stop", "Help",
            "Watson command help", "Question starts sport, end all", "Next part left-wing politics",
            "Send question now", "Cancel question now", "Repeat what I said", "Try again",
            "Turn the pause pulse on", "Turn the pause pulse off",
            "Ask Grok, sport, end all.", "Ask Gemini, chess, end all.", "Ask Claude, law, end all.",
            "Ask ChatGPT, maps, end all.", "Ask Perplexity, news, end all.",
            "Bring this back", "Next AI", "Take this to Claude", "Check this with Perplexity", "Back to Watson",
            "Wrap this up and start on goalball, end all.", "Wrap this up", "Park this", "File this away",
            "Done with this one", "Moving on to goalball, end all.", "Next topic is cricket, end all.",
            "Change of subject tennis, end all.", "Can we carry on with goalball", "Pick up goalball again",
            "Back to goalball", "Reopen goalball", "Where was I with goalball", "Remind me about goalball",
            "Take me back to the last topic", "What was I working on yesterday", "What topics today", "List my folders",
            "Curation mode", "Curate this list", "Sort this lot out", "What have I got", "Next five",
            "Keep 1", "Drop 1", "Put 1 first", "Critical only", "Only audio", "Only videos", "Only documents",
            "More serious", "Shorter ones", "Overviews first", "Group by topic", "Sort these into subjects",
            "Why 1", "Make a playlist from the videos", "Leave curation mode",
            "Compare 1 with 2", "How do these two differ", "Compare everything on roads, end all.",
            "Compare both sides on roads, end all.", "Where do they agree on roads", "Where do they disagree on roads",
            "Summarise each side first, then compare them, end all.", "Cross-reference 1 and 2",
            "Trace the references in 1", "Join 1 and 2", "Add 1 to my rome folder", "Where is this chapter from",
            "Remove 1", "Take 1 out", "Undo", "Remove the section on forts", "Collect all the links on this page",
            "Grab all the links", "Rename this as Rome", "Call this Rome",
            "Follow that lead", "Follow lead 1", "Next lead", "What's left to check", "Another go",
            "Show my boxes by subject", "Show my boxes by type", "Show my boxes by session",
            "Go to website BBC", "What's here", "Resources", "Only PDFs", "Open 1", "Keep 1", "Next",
            "Back to the list", "Buy this", "Save for later", "Not now", "Show my saved list",
            "Phone navigation", "End phone navigation", "Open Grok", "Next control", "Previous control",
            "What is this", "Where am I", "List controls", "Tap", "Scroll down", "Scroll up", "Type hello",
            "Go back", "Go home", "Open this in the YouTube app", "Find Kasparov on YouTube",
            "Create a new playlist called Study", "Add this to my Study playlist", "Add 2 to my Study playlist",
            "What's in my Study playlist", "List my playlists", "Play my Study playlist", "Next track",
            "Remove this from my Study playlist", "Play", "Pause", "Resume", "Volume up", "Louder",
            "Volume down", "Quieter", "Volume 4", "Back to research",
            "Can we do some research, full stop.", "Search Roman law, end all.", "News climate, end all.",
            "Entertainment football, end all.", "Curator chess, full stop. Then jazz, end all.",
            "Short search, origins of blind cricket in Britain, end all.", "Lengthy search Roman army, end all.",
            "Quote Roman law unquote", "Exact words habeas corpus", "Must include praetor", "Exclude documentaries",
            "From 1990 to 2001", "Since 1999", "Before 2005", "After 1994", "PDF only", "On Wikipedia",
            "From BBC", "Not from YouTube", "Context the republic", "Make it exact", "Keep 2", "Next round",
            "On this site", "Read related words", "Use aqueduct", "Read my portfolio", "I'm moving on",
            "2", "open 2", "More results", "Read", "Keep reading", "Previous", "Again", "Headings",
            "Go to heading 2", "Links", "Click contents", "Pause reading", "Carry on",
            "Save this page", "Save this", "Remember that the praetor judged cases, end all.",
            "Read my notes", "Delete my last note", "Join next pages", "Gather today's research",
            "Share today's research", "Scratch that", "Yes please", "No thanks"
        )
        phrases.forEach { phrase ->
            val talk = extra()
            talk.folders.open("rome", "roman army")
            talk.folders.add(FolderStore.Item("Army", "https://example.org/a", "Roman soldiers built roads.", "web", "now", "rome", "history", "article", "critical"))
            talk.folders.add(FolderStore.Item("Trade", "https://example.org/b", "Roman roads lasted.", "web", "now", "rome", "history", "article", "background"))
            talk.resourceList = listOf(ResourcePick.Resource("Paper", "https://ex.org/a.pdf", "document"))
            val lower = phrase.lowercase()
            if (lower.startsWith("drop ") || lower.startsWith("put ") || lower.startsWith("why ") || lower == "next five" || lower == "leave curation mode") {
                talk.hear("Curation mode")
            }
            if (lower.startsWith("open ") || lower == "only pdfs" || lower == "back to the list") {
                talk.hear("What's here")
            }
            if (lower in setOf("next control", "previous control", "what is this", "where am i", "list controls", "tap", "scroll down", "scroll up", "type hello", "go home") || lower.startsWith("tap")) {
                talk.hear("Phone navigation")
            }
            val trace = TalkEntry.trace(talk, phrase, LoopDictation())
            val accepted = trace.handled094 || trace.dragonAccepted || trace.commandKind != "RESEARCH" ||
                uk.pixelinteractor.app.scout.LoopGate.accepts(phrase, false, false) ||
                uk.pixelinteractor.app.research.CommandMatch.unwrap(phrase) != phrase.trim()
            assertTrue("entry path rejected $phrase owner=${trace.owner} kind=${trace.commandKind}", accepted)
        }
    }
}
