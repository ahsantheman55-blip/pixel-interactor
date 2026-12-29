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

    data class Reply(
        val handled: Boolean,
        val speak: String = "",
        val askApp: String = "",
        val prompt: String = "",
        val openUrl: String = "",
        val openApp: String = "",
        val bringBack: Boolean = false,
        val search: String = "",
        val keepListening: Boolean = false
    )

    fun hear(raw: String): Reply {
        val unwrapped = CommandMatch.unwrap(LoopPunct.commandForm(raw))
        val text = LoopPunct.commandForm(unwrapped)
        val lower = LoopPunct.normal(text)
        if (pendingConfirm.isNotBlank()) {
            if (CommandMatch.yes(text)) {
                val action = pendingConfirm
                pendingConfirm = ""
                return Reply(true, "Doing $action.", keepListening = phoneMode)
            }
            if (CommandMatch.no(text)) {
                pendingConfirm = ""
                return Reply(true, "Left as it is.")
            }
        }
        if (lower == "yes please" || lower == "thats right" || lower == "that's right" || lower == "go on") {
            return Reply(true, "Go on.")
        }
        if (lower == "no thanks") return Reply(true, "All right.")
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
            return Reply(true, "Phone navigation is off.")
        }
        if (phoneMode) return phone(text, lower)
        ask(text, lower)?.let { return it }
        folders(text, lower)?.let { return it }
        curation(text, lower)?.let { return it }
        documents(text, lower)?.let { return it }
        leads(text, lower)?.let { return it }
        picker(text, lower)?.let { return it }
        buying(lower)?.let { return it }
        if (lower == "open this in the youtube app") {
            return Reply(true, "Opening the YouTube app.", openApp = "com.google.android.youtube", keepListening = true)
        }
        if (lower == "back to watson") return Reply(true, "Back in Watson.")
        return Reply(false)
    }

    private fun ask(text: String, lower: String): Reply? {
        val app = AiApps.named(text)
        if (lower.startsWith("ask ") && app != null) {
            val question = text.replace(Regex("""(?i)^ask\s+${app.name}\s*,?\s*"""), "").trim()
            lastAi = app.name
            lastPrompt = AiApps.prompt(question.ifBlank { folders.currentFolder()?.question.orEmpty() }, folders.currentFolder()?.items?.map { it.title }.orEmpty())
            folders.open(folders.current.ifBlank { question.take(40).ifBlank { "research" } }, question)
            return Reply(true, "Asking ${app.name}.", askApp = app.name, prompt = lastPrompt, keepListening = true)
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
                    item.title, item.link, "", item.source.ifBlank { lastAi }, FolderStore.stamp(),
                    folder.name, folder.name, FolderStore.typeOf(item.link, item.kind), item.label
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
            val ranked = ranked()
            return Reply(true, "Curation mode. ${speakItems(ranked.take(5))}")
        }
        if (!curation && lower !in setOf("what have i got", "next five", "leave curation mode") && !lower.startsWith("show my boxes by ")) return null
        if (lower == "leave curation mode") {
            curation = false
            return Reply(true, "Left curation mode.")
        }
        if (lower == "what have i got") return Reply(true, speakItems(ranked()))
        if (lower == "next five") return Reply(true, speakItems(ranked().drop(5).take(5)))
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
            val item = ranked().getOrNull(n - 1) ?: return Reply(true, "There is no item $n.")
            return Reply(true, CurationRank.why(item, folders.currentFolder()?.question.orEmpty()))
        }
        if (lower.startsWith("keep ") && curation) {
            val n = PlaylistName.number(lower.removePrefix("keep ").trim()) ?: return null
            folders.pin((n - 1).coerceAtLeast(0))
            return Reply(true, "Kept $n.")
        }
        if (lower.startsWith("drop ")) {
            val n = PlaylistName.number(lower.removePrefix("drop ").trim()) ?: return Reply(true, "Say drop and a number.")
            val item = folders.remove(n - 1)
            return Reply(true, if (item == null) "There is no item $n." else "Dropped ${item.title}.")
        }
        if (lower.startsWith("put ") && lower.endsWith(" first")) {
            val n = PlaylistName.number(lower.removePrefix("put ").removeSuffix(" first").trim())
            if (n != null) folders.pin(n - 1)
            return Reply(true, "Put $n first.")
        }
        if (lower == "make a playlist from the videos") {
            val videos = ranked().filter { it.type == "video" }
            return Reply(true, if (videos.isEmpty()) "There are no videos in this folder." else "Playlist ready with ${videos.size} videos.")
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
            val a = itemText(items, it.groupValues[1])
            val b = itemText(items, it.groupValues[2])
            val theme = Regex("""(?i)focus on\s+(.+)$""").find(text)?.groupValues?.get(1).orEmpty()
            return Reply(true, DocRules.compare(a, b, LoopPunct.stripTerminators(theme)))
        }
        if (lower.startsWith("compare everything on ")) {
            val theme = text.substringAfter("on ").trim()
            val joined = items.joinToString("\n") { it.text.ifBlank { it.title } }
            return Reply(true, DocRules.compare(joined, joined, theme))
        }
        if (lower.startsWith("where do they agree on ")) return Reply(true, DocRules.agree(items.getOrNull(0)?.text.orEmpty(), items.getOrNull(1)?.text.orEmpty(), text.substringAfter("on ")))
        if (lower.startsWith("where do they disagree on ")) return Reply(true, DocRules.disagree(items.getOrNull(0)?.text.orEmpty(), items.getOrNull(1)?.text.orEmpty(), text.substringAfter("on ")))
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
            return Reply(true, DocRules.chapterSource(joined, 1))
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
            folder.items.forEach { item ->
                if (item.text.isNotBlank()) folders.add(item.copy(text = DocRules.removeSection(item.text, topic)))
            }
            return Reply(true, "Removed the section on $topic.")
        }
        if (lower.startsWith("rename this as ") || lower.startsWith("call this ")) {
            val name = text.substringAfter("as ").substringAfter("this ").trim()
            folders.rename(name)
            return Reply(true, "Renamed as $name.")
        }
        if (lower == "collect all the links on this page" || lower == "grab all the links") {
            return Reply(true, "Collecting the links on this page.")
        }
        if (lower.startsWith("trace the references in ")) {
            lastPrompt = AiApps.prompt("Trace the references in ${text.substringAfter("in ")}")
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
            val source = item?.text?.ifBlank { item.title } ?: folder?.question.orEmpty()
            val keys = LeadChase.keywords(source)
            lastLeadQuery = keys.joinToString(" ")
            folders.setLeads((folder?.leads.orEmpty() + keys).distinct())
            return Reply(true, "Following that lead.", search = lastLeadQuery)
        }
        if (lower == "next lead") {
            val folder = folders.currentFolder()
            val next = LeadChase.nextLead(folder?.leads.orEmpty(), folder?.seen.orEmpty().map { it.lowercase() }.toSet())
            return if (next == null) Reply(true, "There is no next lead.") else Reply(true, "Next lead: $next.", search = next)
        }
        if (lower == "what's left to check" || lower == "whats left to check") {
            val folder = folders.currentFolder()
            val left = LeadChase.remaining(folder?.leads.orEmpty(), folder?.seen.orEmpty().map { it.lowercase() }.toSet())
            return Reply(true, if (left.isEmpty()) "Nothing is left to check." else left.joinToString(", "))
        }
        if (lower == "another go") {
            val again = LeadChase.keywords(lastReply.ifBlank { lastLeadQuery }).reversed().joinToString(" ")
            return Reply(true, "Trying different words.", search = again.ifBlank { lastLeadQuery })
        }
        return null
    }

    private fun picker(text: String, lower: String): Reply? {
        if (lower.startsWith("go to website ")) {
            val name = text.removePrefix("go to website ").substringBefore(" for ").trim()
            return Reply(true, "Opening $name.", openUrl = name)
        }
        if (lower == "what's here" || lower == "whats here" || lower == "resources") {
            return Reply(true, ResourcePick.counts(resourceList))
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
        if (lower == "buy this") return Reply(true, "Opening the purchase page. You confirm the payment yourself.")
        if (lower == "save for later") return Reply(true, "Saved for later.")
        if (lower == "not now") return Reply(true, "Carrying on.")
        if (lower == "show my saved list") return Reply(true, if (savedBuys.isEmpty()) "Your saved list is empty." else savedBuys.joinToString(", "))
        return null
    }

    private fun phone(text: String, lower: String): Reply {
        if (PhoneNav.needsConfirm(lower) && pendingConfirm.isBlank()) {
            pendingConfirm = text
            return Reply(true, "This would $text. Say yes please to go ahead, or no thanks.", keepListening = true)
        }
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
