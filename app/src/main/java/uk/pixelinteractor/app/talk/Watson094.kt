package uk.pixelinteractor.app.talk

import uk.pixelinteractor.app.research.AiApps
import uk.pixelinteractor.app.research.CommandMatch
import uk.pixelinteractor.app.research.CurationRank
import uk.pixelinteractor.app.research.DocRules
import uk.pixelinteractor.app.research.FolderStore
import uk.pixelinteractor.app.research.HapticCue
import uk.pixelinteractor.app.research.LeadChase
import uk.pixelinteractor.app.research.PhoneNav
import uk.pixelinteractor.app.research.ResourcePick
import uk.pixelinteractor.app.scout.LoopPunct
import uk.pixelinteractor.app.scout.PlaylistName
import java.io.File

class Watson094(dir: File) {
    val folders = FolderStore(File(dir, "watson_folders.json"))
    val haptic = HapticCue()
    var phoneMode = false
    var curation = false
    var pendingConfirm = ""
    var lastPrompt = ""
    var lastAi = "Grok"
    var lastReply = ""
    var lastLeadQuery = ""
    var paidMentioned = false
    var savedBuys = mutableListOf<String>()
    var resourceList: List<ResourcePick.Resource> = emptyList()
    var resourceOffset = 0
    var lastRemoved: FolderStore.Item? = null
    var askCollecting = false
    var askBuffer = ""
    var pendingGuess = ""
    var curationOffset = 0
    var rankedView: List<FolderStore.Item> = emptyList()
    var compareLeft = 0
    var compareRight = 1
    var chapterAt = 1
    var lastPurchaseUrl = ""
    var lastPaidTitle = ""
    var consentChoice = "reject"
    val consentBySite = mutableMapOf<String, String>()
    var currentDocText = ""
    var currentDocTitle = ""
    var phoneCursor = 0
    var checkedLeads = mutableSetOf<String>()
    var resourceMode = false

    data class Reply(
        val handled: Boolean,
        val speak: String = "",
        val askApp: String = "",
        val prompt: String = "",
        val openUrl: String = "",
        val openApp: String = "",
        val bringBack: Boolean = false,
        val search: String = "",
        val keepListening: Boolean = false,
        val stopListening: Boolean = false,
        val rewritten: String = "",
        val playlistVideos: List<String> = emptyList(),
        val collectedLinks: List<String> = emptyList(),
        val haptic: String = ""
    )

    fun hear(raw: String): Reply {
        val unwrapped = CommandMatch.unwrap(raw)
        val text = LoopPunct.commandForm(unwrapped)
        val lower = LoopPunct.normal(text)
        if (pendingGuess.isNotBlank()) {
            if (CommandMatch.yes(text) || lower == "yes please" || lower == "go on" || lower == "thats right") {
                val guess = pendingGuess
                pendingGuess = ""
                return hear(guess)
            }
            if (CommandMatch.no(text) || lower == "no thanks") {
                pendingGuess = ""
                return Reply(true, "Left as it is.")
            }
        }
        if (pendingConfirm.isNotBlank()) {
            if (CommandMatch.yes(text) || lower == "yes please") {
                val action = pendingConfirm
                pendingConfirm = ""
                return Reply(true, "PHONE:$action", keepListening = phoneMode)
            }
            if (CommandMatch.no(text) || lower == "no thanks") {
                pendingConfirm = ""
                return Reply(true, "Left as it is.")
            }
        }
        if (askCollecting) {
            if (LoopPunct.isCancel(raw) || lower == "scratch that") {
                askCollecting = false
                askBuffer = ""
                return Reply(true, "Request discarded.")
            }
            val piece = LoopPunct.stripTerminators(raw)
            if (piece.isNotBlank()) askBuffer = listOf(askBuffer, piece).filter { it.isNotBlank() }.joinToString(" ")
            if (LoopPunct.hasEndAll(raw) || lower == "end all" || lower == "send question now") {
                askCollecting = false
                return finishAsk(askBuffer)
            }
            return Reply(true, "")
        }
        if (lower == "back to watson") return Reply(true, "Back in Watson.", stopListening = true, haptic = "back")
        if (lower == "back to the list" || lower == "back to research") return Reply(false, rewritten = text)
        if (lower == "stop" || lower == "help" || lower == "read" || lower == "keep reading") {
            if (phoneMode && lower == "stop") {
                phoneMode = false
                return Reply(true, "Phone navigation is off.", stopListening = true)
            }
            return Reply(false, rewritten = text)
        }
        if (legacyCommand(lower)) return Reply(false, rewritten = text)
        if ((lower == "yes please" || lower == "thats right" || lower == "go on" || lower == "no thanks") && pendingConfirm.isBlank() && pendingGuess.isBlank()) {
            return Reply(false, rewritten = text)
        }
        if (lower == "repeat what i said") return Reply(true, lastPrompt.ifBlank { "I have nothing to repeat." })
        if (lower == "turn the pause pulse on") {
            haptic.enabled = true
            return Reply(true, "Pause pulse is on.")
        }
        if (lower == "turn the pause pulse off") {
            haptic.enabled = false
            return Reply(true, "Pause pulse is off.")
        }
        if (lower == "phone navigation") {
            phoneMode = true
            return Reply(true, "Phone navigation is on.", keepListening = true)
        }
        if (lower == "end phone navigation") {
            phoneMode = false
            return Reply(true, "Phone navigation is off.", stopListening = true)
        }
        if (phoneMode) return phone(text, lower)
        if (unwrapped != raw && LoopPunct.normal(unwrapped) != LoopPunct.normal(raw)) {
            val inner = hear(unwrapped)
            if (inner.handled) return inner
            return Reply(false, rewritten = unwrapped)
        }
        ask(raw, text, lower)?.let { return it }
        folders(text, lower)?.let { return it }
        curation(text, lower)?.let { return it }
        documents(text, lower)?.let { return it }
        leads(text, lower)?.let { return it }
        picker(text, lower)?.let { return it }
        buying(lower)?.let { return it }
        if (lower == "open this in the youtube app") {
            return Reply(true, "Opening the YouTube app.", openApp = "com.google.android.youtube", keepListening = true)
        }
        val guess = CommandMatch.best(text, guideCommands)
        if (guess != null && !guess.sure && guess.score >= 60) {
            pendingGuess = guess.command
            return Reply(true, "Did you mean ${guess.command}? Say yes please or no thanks.")
        }
        return Reply(false, rewritten = text)
    }

    private val guideCommands = listOf(
        "curation mode", "phone navigation", "follow that lead", "bring this back", "back to watson",
        "wrap this up", "list my folders", "what's here", "buy this", "next ai"
    )

    private fun legacyCommand(lower: String): Boolean {
        if (resourceMode && (lower == "next" || lower == "previous")) return false
        if (lower in setOf("back to research", "next", "previous", "go back", "stop", "help", "play", "pause", "resume")) return true
        if (lower.startsWith("add ") && lower.contains("playlist")) return true
        if (lower.startsWith("remove this from")) return true
        if (lower.startsWith("play my ") || lower.startsWith("what's in my ") || lower.startsWith("whats in my ")) return true
        if (!curation && !phoneMode && (lower.startsWith("open ") || lower.startsWith("keep "))) return true
        if (lower.startsWith("go on ")) return true
        return false
    }

    private fun finishAsk(question: String): Reply {
        val app = AiApps.named(question) ?: AiApps.order.first { it.name == lastAi }
        lastAi = app.name
        val body = LoopPunct.stripTerminators(question).replace(Regex("""(?i)^ask\s+${app.name}\s*,?\s*"""), "").trim()
        lastPrompt = AiApps.prompt(body.ifBlank { folders.currentFolder()?.question.orEmpty() }, folders.currentFolder()?.items?.map { it.title }.orEmpty())
        folders.open(folders.current.ifBlank { body.take(40).ifBlank { "research" } }, body)
        return Reply(true, "Asking ${app.name}.", askApp = app.name, prompt = lastPrompt, keepListening = true, haptic = "sent")
    }

    private fun ask(raw: String, text: String, lower: String): Reply? {
        val app = AiApps.named(text)
        if (lower.startsWith("ask ") && app != null) {
            lastAi = app.name
            if (!LoopPunct.hasEndAll(raw) && LoopPunct.normal(raw) != "end all") {
                askCollecting = true
                askBuffer = LoopPunct.stripTerminators(raw)
                return Reply(true, "")
            }
            return finishAsk(raw)
        }
        if (lower == "bring this back") return Reply(true, "Bringing the answer back.", bringBack = true)
        if (lower == "next ai") {
            val next = AiApps.nextAfter(lastAi) ?: return Reply(true, "There is no next AI app.")
            lastAi = next.name
            lastPrompt = AiApps.prompt(folders.currentFolder()?.question.orEmpty(), folders.currentFolder()?.items?.map { it.title }.orEmpty())
            return Reply(true, "Asking ${next.name}.", askApp = next.name, prompt = lastPrompt, keepListening = true)
        }
        if (lower.startsWith("take this to ")) {
            val target = AiApps.named(text) ?: return Reply(true, "I do not know that AI app.")
            lastAi = target.name
            lastPrompt = AiApps.prompt(lastReply.ifBlank { folders.currentFolder()?.question.orEmpty() })
            return Reply(true, "Taking this to ${target.name}.", askApp = target.name, prompt = lastPrompt, keepListening = true)
        }
        if (lower.startsWith("check this with ")) {
            val target = AiApps.named(text) ?: AiApps.order.last()
            lastAi = target.name
            lastPrompt = "Check this carefully and list any mistakes.\n$lastReply"
            return Reply(true, "Checking this with ${target.name}.", askApp = target.name, prompt = lastPrompt, keepListening = true)
        }
        return null
    }

    fun absorbReply(reply: String): String {
        lastReply = reply
        if (AiApps.limitReached(reply)) return "That app says a limit has been reached. Say next AI to try the next one."
        val found = AiApps.parseReply(reply)
        val folder = folders.currentFolder() ?: folders.open("research")
        found.forEach { item ->
            folders.add(
                FolderStore.Item(
                    item.title, item.link, reply, item.source.ifBlank { lastAi }, FolderStore.stamp(),
                    folder.name, item.title.substringBefore(" ").ifBlank { folder.name }, FolderStore.typeOf(item.link, item.kind), item.label
                )
            )
        }
        return "I found ${found.size} items."
    }

    private fun folders(text: String, lower: String): Reply? {
        Regex("""(?i)^(?:wrap this up and start on|moving on to|next topic is|change of subject)\s+(.+)$""").find(text)?.let {
            folders.wrap()
            val topic = LoopPunct.stripTerminators(it.groupValues[1])
            folders.open(topic, topic)
            return Reply(true, "Started ${topic}.")
        }
        if (lower in setOf("wrap this up", "park this", "file this away", "done with this one")) {
            val folder = folders.wrap()
            return Reply(true, if (folder == null) "No folder is open." else "Saved ${folder.name}.")
        }
        Regex("""(?i)^(?:can we carry on with|pick up|back to|reopen|where was i with|remind me about)\s+(.+)$""").find(text)?.let {
            val words = it.groupValues[1]
            if (LoopPunct.normal(words) in setOf("research", "the list", "watson")) return@let
            val whenWord = when {
                words.contains("yesterday") -> "yesterday"
                words.contains("last week") -> "last week"
                else -> ""
            }
            val folder = folders.fuzzy(words, whenWord) ?: return Reply(true, "I could not find that topic.")
            folders.open(folder.name)
            return Reply(true, folders.spoken(folder))
        }
        if (lower == "take me back to the last topic") {
            val folder = folders.all().lastOrNull() ?: return Reply(true, "There is no last topic.")
            folders.open(folder.name)
            return Reply(true, folders.spoken(folder))
        }
        if (lower == "what was i working on yesterday") {
            val folder = folders.all().lastOrNull { it.updated.contains(FolderStore.yesterday()) }
            if (folder != null) folders.open(folder.name)
            return Reply(true, folder?.let { folders.spoken(it) } ?: "I have no topic from yesterday.")
        }
        if (lower == "what topics today" || lower == "list my folders") {
            val names = folders.all().joinToString(", ") { it.name }
            return Reply(true, if (names.isBlank()) "You have no folders yet." else names)
        }
        return null
    }

    private fun curation(text: String, lower: String): Reply? {
        if (lower in setOf("curation mode", "curate this list", "sort this lot out")) {
            curation = true
            curationOffset = 0
            rankedView = ranked()
            return Reply(true, "Curation mode. ${speakItems(rankedView.take(5))}")
        }
        if (!curation && lower !in setOf("what have i got", "next five", "leave curation mode") && !lower.startsWith("show my boxes by ")) return null
        if (lower == "leave curation mode") {
            curation = false
            return Reply(true, "Left curation mode.")
        }
        if (lower == "what have i got") {
            rankedView = ranked()
            curationOffset = 0
            return Reply(true, speakItems(rankedView.take(5)))
        }
        if (lower == "next five") {
            if (rankedView.isEmpty()) rankedView = ranked()
            curationOffset += 5
            return Reply(true, speakItems(rankedView.drop(curationOffset).take(5)))
        }
        if (lower == "critical only") return Reply(true, speakItems(ranked(criticalOnly = true)))
        if (lower == "only audio") return Reply(true, speakItems(ranked(typeOnly = "audio")))
        if (lower == "only videos") return Reply(true, speakItems(ranked(typeOnly = "video")))
        if (lower == "only documents") return Reply(true, speakItems(ranked(typeOnly = "document")))
        if (lower == "more serious") return Reply(true, speakItems(ranked(serious = true)))
        if (lower == "shorter ones") return Reply(true, speakItems(ranked(shorter = true)))
        if (lower == "overviews first") return Reply(true, speakItems(ranked(overviews = true)))
        if (lower == "group by topic" || lower == "sort these into subjects") {
            val boxes = CurationRank.boxes(ranked(), "subject")
            return Reply(true, boxes.entries.joinToString(". ") { "${it.key}: ${it.value.size}" })
        }
        if (lower.startsWith("why ")) {
            val n = PlaylistName.number(lower.removePrefix("why ").trim()) ?: return Reply(true, "Say why and a number.")
            if (rankedView.isEmpty()) rankedView = ranked()
            val item = rankedView.getOrNull(n - 1) ?: return Reply(true, "There is no item $n.")
            return Reply(true, CurationRank.why(item, folders.currentFolder()?.question.orEmpty()))
        }
        if (lower.startsWith("keep ") && curation) {
            val n = PlaylistName.number(lower.removePrefix("keep ").trim()) ?: return null
            if (rankedView.isEmpty()) rankedView = ranked()
            val item = rankedView.getOrNull(n - 1) ?: return Reply(true, "There is no item $n.")
            val index = folders.currentFolder()?.items?.indexOfFirst { it.title == item.title } ?: -1
            if (index >= 0) folders.pin(index)
            return Reply(true, "Kept ${item.title}.")
        }
        if (lower.startsWith("drop ")) {
            val n = PlaylistName.number(lower.removePrefix("drop ").trim()) ?: return Reply(true, "Say drop and a number.")
            if (rankedView.isEmpty()) rankedView = ranked()
            val chosen = rankedView.getOrNull(n - 1)
            val index = folders.currentFolder()?.items?.indexOfFirst { it.title == chosen?.title } ?: (n - 1)
            val item = folders.remove(index)
            return Reply(true, if (item == null) "There is no item $n." else "Dropped ${item.title}.")
        }
        if (lower.startsWith("put ") && lower.endsWith(" first")) {
            val n = PlaylistName.number(lower.removePrefix("put ").removeSuffix(" first").trim())
            if (rankedView.isEmpty()) rankedView = ranked()
            val chosen = n?.let { rankedView.getOrNull(it - 1) }
            val index = folders.currentFolder()?.items?.indexOfFirst { it.title == chosen?.title } ?: -1
            if (index >= 0) folders.pin(index)
            return Reply(true, "Put ${chosen?.title ?: n} first.")
        }
        if (lower == "make a playlist from the videos") {
            val videos = ranked().filter { it.type == "video" }
            return Reply(true, if (videos.isEmpty()) "There are no videos in this folder." else "Playlist ready with ${videos.size} videos.", playlistVideos = videos.map { it.link.ifBlank { it.title } })
        }
        if (lower.startsWith("show my boxes by ")) {
            val by = lower.removePrefix("show my boxes by ").trim()
            val boxes = CurationRank.boxes(folders.currentFolder()?.items.orEmpty(), by)
            return Reply(true, boxes.entries.joinToString(". ") { "${it.key}: ${it.value.joinToString(", ") { item -> item.title }}" })
        }
        return null
    }

    private fun documents(text: String, lower: String): Reply? {
        val items = folders.currentFolder()?.items.orEmpty()
        Regex("""(?i)^compare\s+(\S+)\s+with\s+(\S+)""").find(text)?.let {
            compareLeft = (PlaylistName.number(it.groupValues[1]) ?: 1) - 1
            compareRight = (PlaylistName.number(it.groupValues[2]) ?: 2) - 1
            val a = itemText(items, it.groupValues[1])
            val b = itemText(items, it.groupValues[2])
            val theme = Regex("""(?i)focus on\s+(.+)$""").find(text)?.groupValues?.get(1).orEmpty()
            return Reply(true, DocRules.compare(a, b, LoopPunct.stripTerminators(theme)))
        }
        if (lower.startsWith("how do these two differ")) {
            return Reply(true, DocRules.compare(itemText(items, "1"), itemText(items, "2")))
        }
        if (lower.startsWith("compare everything on ") || lower.startsWith("compare both sides on ")) {
            val theme = text.substringAfter("on ").trim()
            val left = items.filterIndexed { i, _ -> i % 2 == 0 }.joinToString("\n") { it.text.ifBlank { it.title } }
            val right = items.filterIndexed { i, _ -> i % 2 == 1 }.joinToString("\n") { it.text.ifBlank { it.title } }
            return Reply(true, DocRules.compare(left.ifBlank { itemText(items, "1") }, right.ifBlank { itemText(items, "2") }, theme))
        }
        if (lower.startsWith("summarise each side first") || lower.startsWith("summarize each side first")) {
            val left = itemText(items, (compareLeft + 1).toString())
            val right = itemText(items, (compareRight + 1).toString())
            return Reply(true, "First side: ${left.take(180)}. Second side: ${right.take(180)}. ${DocRules.compare(left, right)}")
        }
        if (lower.startsWith("where do they agree on ")) return Reply(true, DocRules.agree(itemText(items, (compareLeft + 1).toString()), itemText(items, (compareRight + 1).toString()), text.substringAfter("on ")))
        if (lower.startsWith("where do they disagree on ")) return Reply(true, DocRules.disagree(itemText(items, (compareLeft + 1).toString()), itemText(items, (compareRight + 1).toString()), text.substringAfter("on ")))
        Regex("""(?i)^cross-reference\s+(\S+)\s+and\s+(\S+)""").find(text)?.let {
            val shared = DocRules.sharedSources(itemText(items, it.groupValues[1]), itemText(items, it.groupValues[2]))
            return Reply(true, if (shared.isEmpty()) "They share no links." else shared.joinToString(". "))
        }
        Regex("""(?i)^join\s+(\S+)\s+and\s+(\S+)""").find(text)?.let {
            val left = items.getOrNull((PlaylistName.number(it.groupValues[1]) ?: 1) - 1)
            val right = items.getOrNull((PlaylistName.number(it.groupValues[2]) ?: 2) - 1)
            if (left == null || right == null) return Reply(true, "I need two items to join.")
            val joined = DocRules.joinChapters(listOf(left.title to left.text.ifBlank { left.title }, right.title to right.text.ifBlank { right.title }))
            folders.add(FolderStore.Item("Joined ${left.title} and ${right.title}", "", joined, "Watson", FolderStore.stamp(), folders.current, folders.current, "document", "other"))
            return Reply(true, "Joined as chapters.")
        }
        if (lower == "where is this chapter from") {
            val joined = items.lastOrNull { it.title.startsWith("Joined") }?.text.orEmpty()
            val spoken = DocRules.chapterSource(joined, chapterAt)
            chapterAt += 1
            return Reply(true, spoken)
        }
        Regex("""(?i)^add\s+(\S+)\s+to my\s+(.+?)(?:\s+folder)?$""").find(text)?.let {
            val n = PlaylistName.number(it.groupValues[1]) ?: return@let
            val item = items.getOrNull(n - 1) ?: return Reply(true, "There is no item $n.")
            folders.add(item, it.groupValues[2].trim())
            return Reply(true, "Added ${item.title} to ${it.groupValues[2].trim()}.")
        }
        if (lower.startsWith("remove ") || lower.startsWith("take ") && lower.contains(" out")) {
            val n = PlaylistName.number(lower.replace("remove", "").replace("take", "").replace("out", "").trim())
            val item = if (n != null) folders.remove(n - 1) else null
            lastRemoved = item
            return Reply(true, if (item == null) "There is nothing to remove." else "Removed ${item.title}. Say undo to put it back.")
        }
        if (lower == "undo") {
            val item = folders.undo()
            return Reply(true, if (item == null) "There is nothing to undo." else "Restored ${item.title}.")
        }
        if (lower.startsWith("remove the section on ")) {
            val folder = folders.currentFolder() ?: return Reply(true, "No folder is open.")
            val topic = text.substringAfter("on ").trim()
            folder.items.forEachIndexed { index, item ->
                if (item.text.isNotBlank()) folders.replaceItem(index, item.copy(text = DocRules.removeSection(item.text, topic)))
            }
            return Reply(true, "Removed the section on $topic.")
        }
        if (lower.startsWith("rename this as ") || lower.startsWith("call this ")) {
            val name = text.substringAfter("as ").substringAfter("this ").trim()
            folders.rename(name)
            return Reply(true, "Renamed as $name.")
        }
        if (lower == "collect all the links on this page" || lower == "grab all the links") {
            val links = resourceList.map { it.url }.filter { it.startsWith("http") }
            links.forEach { url ->
                folders.add(FolderStore.Item(url, url, url, "page", FolderStore.stamp(), folders.current, folders.current, "article", "other"))
            }
            return Reply(true, if (links.isEmpty()) "I found no links on this page." else "Collected ${links.size} links.", collectedLinks = links)
        }
        if (lower.startsWith("trace the references in ")) {
            val n = PlaylistName.number(LoopPunct.normal(text.substringAfter("in "))) ?: 1
            val doc = itemText(folders.currentFolder()?.items.orEmpty(), n.toString())
            lastPrompt = AiApps.prompt("Trace the references in this document:\n$doc")
            return Reply(true, "Asking $lastAi to trace those references.", askApp = lastAi, prompt = lastPrompt, keepListening = true)
        }
        return null
    }

    private fun leads(text: String, lower: String): Reply? {
        if (lower == "follow that lead" || lower.startsWith("follow lead ")) {
            val folder = folders.currentFolder()
            val item = if (lower.startsWith("follow lead ")) {
                folder?.items?.getOrNull((PlaylistName.number(lower.removePrefix("follow lead ").trim()) ?: 1) - 1)
            } else folder?.items?.lastOrNull()
            val source = currentDocText.ifBlank { item?.text?.ifBlank { item.title } ?: folder?.question.orEmpty() }
            val keys = LeadChase.keywords(source)
            lastLeadQuery = keys.joinToString(" ")
            folders.setLeads((folder?.leads.orEmpty() + keys).distinct())
            keys.firstOrNull()?.let { checkedLeads += it; folders.markSeen(it) }
            return Reply(true, "Following that lead.", search = lastLeadQuery)
        }
        if (lower == "next lead") {
            val folder = folders.currentFolder()
            val next = LeadChase.nextLead(folder?.leads.orEmpty(), (folder?.seen.orEmpty() + checkedLeads).map { it.lowercase() }.toSet())
            if (next != null) {
                checkedLeads += next
                folders.markSeen(next)
            }
            return if (next == null) Reply(true, "There is no next lead.") else Reply(true, "Next lead: $next.", search = next)
        }
        if (lower == "what's left to check" || lower == "whats left to check") {
            val folder = folders.currentFolder()
            val left = LeadChase.remaining(folder?.leads.orEmpty(), folder?.seen.orEmpty().map { it.lowercase() }.toSet())
            return Reply(true, if (left.isEmpty()) "Nothing is left to check." else left.joinToString(", "))
        }
        if (lower == "another go") {
            val again = LeadChase.keywords(lastReply.ifBlank { currentDocText }.ifBlank { lastLeadQuery }).joinToString(" ") + " similar documents"
            return Reply(true, "Trying different words.", search = again.ifBlank { lastLeadQuery })
        }
        return null
    }

    private fun picker(text: String, lower: String): Reply? {
        if (lower.startsWith("go to website ")) {
            val name = text.removePrefix("go to website ").substringBefore(" for ").trim()
            val topic = if (text.contains(" for ")) text.substringAfter(" for ").trim() else ""
            val query = listOf(name, topic).filter { it.isNotBlank() }.joinToString(" ")
            return Reply(true, "Opening $name.", openUrl = "https://www.google.com/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}")
        }
        if (lower == "what's here" || lower == "whats here" || lower == "resources") {
            resourceMode = true
            resourceOffset = 0
            return Reply(true, ResourcePick.counts(resourceList) + " " + speakResources(resourceList.take(5)))
        }
        if (resourceMode && lower == "next") {
            resourceOffset += 5
            return Reply(true, speakResources(resourceList.drop(resourceOffset).take(5)))
        }
        if (resourceMode && lower.startsWith("keep ")) {
            val n = PlaylistName.number(lower.removePrefix("keep ").trim())
            val hit = n?.let { resourceList.getOrNull(it - 1) }
            if (hit != null) {
                folders.add(FolderStore.Item(hit.title, hit.url, hit.title, "page", FolderStore.stamp(), folders.current, folders.current, hit.kind, "other"))
                return Reply(true, "Kept ${hit.title}.")
            }
        }
        if (lower == "only pdfs") return Reply(true, speakResources(ResourcePick.filter(resourceList, "document")))
        if (lower == "only audio" && resourceList.isNotEmpty()) return Reply(true, speakResources(ResourcePick.filter(resourceList, "audio")))
        if (lower == "only videos" && resourceList.isNotEmpty() && !curation) return Reply(true, speakResources(ResourcePick.filter(resourceList, "video")))
        if (lower == "back to the list") return Reply(true, speakResources(resourceList.drop(resourceOffset).take(5)))
        if (lower.startsWith("open ") && resourceList.isNotEmpty()) {
            val words = text.removePrefix("open ").trim()
            val number = PlaylistName.number(words)
            val hit = if (number != null) resourceList.getOrNull(number - 1) else ResourcePick.matchTitle(resourceList, words).singleOrNull()
            if (hit != null) return Reply(true, "Opening ${hit.title}.", openUrl = hit.url)
        }
        return null
    }

    private fun buying(lower: String): Reply? {
        if (lower == "buy this") return Reply(true, "Opening the purchase page. You confirm the payment yourself.", openUrl = lastPurchaseUrl)
        if (lower == "save for later") {
            if (lastPaidTitle.isNotBlank()) savedBuys += lastPaidTitle
            return Reply(true, "Saved for later.")
        }
        if (lower == "not now") return Reply(true, "Carrying on.")
        if (lower == "show my saved list") return Reply(true, if (savedBuys.isEmpty()) "Your saved list is empty." else savedBuys.joinToString(", "))
        return null
    }

    private fun phone(text: String, lower: String): Reply {
        if (PhoneNav.needsConfirm(lower) && pendingConfirm.isBlank()) {
            pendingConfirm = text
            return Reply(true, "This would $text. Say yes please to go ahead, or no thanks.", keepListening = true)
        }
        if (lower in setOf("back to watson", "help", "read", "stop")) return Reply(false, rewritten = text)
        return Reply(true, "PHONE:$text", keepListening = true)
    }

    private fun ranked(
        criticalOnly: Boolean = false,
        typeOnly: String = "",
        serious: Boolean = false,
        shorter: Boolean = false,
        overviews: Boolean = false
    ) = CurationRank.rank(
        folders.currentFolder()?.items.orEmpty(),
        folders.currentFolder()?.question.orEmpty(),
        criticalOnly, typeOnly, serious, shorter, overviews
    )

    private fun speakItems(items: List<FolderStore.Item>): String {
        if (items.isEmpty()) return "This folder is empty."
        return items.mapIndexed { i, item -> "${i + 1}. ${item.title}, ${item.type}, ${item.label}" }.joinToString(". ")
    }

    private fun speakResources(items: List<ResourcePick.Resource>): String {
        if (items.isEmpty()) return "There is nothing of that kind here."
        return items.take(5).mapIndexed { i, item -> "${i + 1}. ${item.title}, ${item.kind}" }.joinToString(". ")
    }

    private fun itemText(items: List<FolderStore.Item>, token: String): String {
        val n = PlaylistName.number(token) ?: return ""
        val item = items.getOrNull(n - 1) ?: return ""
        return item.text.ifBlank { item.title }
    }
}
