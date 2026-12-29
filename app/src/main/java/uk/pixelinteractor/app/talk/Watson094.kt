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

class Watson094(private val dir: File) {
    val folders = FolderStore(File(dir, "watson_folders.json"))
    val boxes = uk.pixelinteractor.app.research.BoxStore(File(dir, "watson_boxes.json"))
    val haptic = HapticCue()
    private val buyFile = File(dir, "watson_saved_buys.json")
    private val consentFile = File(dir, "watson_consent.json")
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
    var leftSideText = ""
    var rightSideText = ""
    var lastPhonePackage = ""
    var lastPhoneCount = -1
    var sectionUndo: Pair<Int, FolderStore.Item>? = null
    val announcedPaid = mutableSetOf<String>()
    var pendingPaywallQuery = ""
    var internetSession = false
    var listingControls = false
    var controlOffset = 0
    var showAllControls = false
    var lastSpokenList: List<FolderStore.Item> = emptyList()
    var justConfirmed = false
    var pendingPhone = ""
    var crawlCount = 0
    val trail = mutableListOf<String>()
    var onwardLinks: List<Pair<String, String>> = emptyList()
    var controlBook: uk.pixelinteractor.app.research.ControlBook.Listing = uk.pixelinteractor.app.research.ControlBook.Listing()
    val usedControlKeys = mutableSetOf<String>()
    var talkBackLearning = false
    var headingLevel = 0
    val recentApps = mutableListOf<String>()
    var blockedUrl = ""
    var activeMode = ModeRouter.Mode.FREE
    var lastList = ""
    var currentDocUrl = ""
    var mediaContext = false
    var autoSaveSession = false
    var pendingSave = ""
    var switcherCards: List<String> = emptyList()
    var browseKind = ""
    var browseIndex = 0
    var browseItems: List<String> = emptyList()
    var headingLevelFilter = 0
    val learnedControls = mutableListOf<String>()
    var controlGuess = ""

    fun routerState() = ModeRouter.State(
        mode = activeMode,
        pendingYesNo = pendingGuess.isNotBlank() || pendingConfirm.isNotBlank() || pendingPaywallQuery.isNotBlank() || pendingSave.isNotBlank(),
        listing = listingControls,
        lastList = lastList,
        curation = curation
    )

    fun enterMode(mode: ModeRouter.Mode, curationOn: Boolean = false, internet: Boolean = false) {
        listingControls = false
        controlOffset = 0
        phoneCursor = 0
        pendingConfirm = ""
        browseKind = ""
        browseItems = emptyList()
        activeMode = mode
        phoneMode = mode == ModeRouter.Mode.APPLICATION
        curation = curationOn && mode == ModeRouter.Mode.RESEARCH
        internetSession = internet && mode == ModeRouter.Mode.RESEARCH
        if (!internetSession) onwardLinks = emptyList()
        mediaContext = mode == ModeRouter.Mode.ENTERTAINMENT
        resourceMode = false
    }

    fun leaveMode() {
        enterMode(ModeRouter.Mode.FREE)
        askCollecting = false
    }

    private fun mediaKindOf(url: String): String = when {
        uk.pixelinteractor.app.youtube.YouTubeLinks.channelUrl(url) != null -> "channel"
        uk.pixelinteractor.app.youtube.YouTubeLinks.playlistUrl(url) != null -> "playlist"
        uk.pixelinteractor.app.youtube.YouTubeLinks.videoUrl(url) != null -> "video"
        else -> "link"
    }

    init {
        loadBuys()
        loadConsent()
    }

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
        val haptic: String = "",
        val bringWatson: Boolean = false
    )

    fun hear(raw: String): Reply {
        val unwrapped = AskRoute.rewriteIfAsk(CommandMatch.unwrap(raw))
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
        if (pendingPaywallQuery.isNotBlank() && (CommandMatch.yes(text) || lower == "yes please" || lower == "go on")) {
            val query = pendingPaywallQuery
            pendingPaywallQuery = ""
            return Reply(true, "Looking for an open copy.", search = query)
        }
        if (pendingPaywallQuery.isNotBlank() && (CommandMatch.no(text) || lower == "no thanks" || lower == "not now")) {
            pendingPaywallQuery = ""
            return Reply(true, "Staying on this page.")
        }
        if (pendingConfirm.isNotBlank()) {
            if (CommandMatch.yes(text) || lower == "yes please") {
                val action = pendingConfirm
                pendingConfirm = ""
                justConfirmed = true
                return Reply(true, "PHONE:$action", keepListening = phoneMode)
            }
            if (CommandMatch.no(text) || lower == "no thanks") {
                pendingConfirm = ""
                return Reply(true, "Left as it is.")
            }
        }
        if (askCollecting) {
            if (lower == "stop" || lower == "help" || lower == "back to watson") {
                askCollecting = false
                askBuffer = ""
                if (lower == "back to watson") return Reply(true, "Back in Watson.", stopListening = true, bringWatson = true, haptic = "back")
                return Reply(false, rewritten = text)
            }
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
        val route = SpokenRoute.decide(raw, SpokenRoute.State(phoneMode, resourceMode, curation, askCollecting))
        if (lower == "back to watson") {
            phoneMode = false
            resourceMode = false
            return Reply(true, "Back in Watson.", stopListening = true, haptic = "back", bringWatson = true)
        }
        if (lower == "back to the list") {
            resourceMode = true
            return Reply(true, speakResources(spokenPage()))
        }
        if (lower == "back to research") {
            resourceMode = false
            return Reply(false, rewritten = text)
        }
        if (lower == "open this in the youtube app") {
            return Reply(true, "Opening the YouTube app.", openApp = "com.google.android.youtube", keepListening = true)
        }
        if (route.owner == "legacy") return Reply(false, rewritten = text)
        if (phoneMode && !letsWatsonThrough(lower)) return phone(text, lower)
        if (resourceMode && (lower == "next" || lower == "previous" || lower.startsWith("open ") || lower.startsWith("keep ") || lower == "only pdfs" || lower == "only audio" || lower == "only videos")) {
            picker(text, lower)?.let { return it }
        }
        if (!phoneMode && !resourceMode && !curation && (lower == "stop" || lower == "help" || lower == "read" || lower == "keep reading" || lower == "next" || lower == "previous" || lower == "go back")) {
            return Reply(false, rewritten = text)
        }
        if (legacyCommand(lower) && route.owner != "resource" && route.owner != "phone") return Reply(false, rewritten = text)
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
            listingControls = false
            controlOffset = 0
            return Reply(true, "Phone navigation is off.", stopListening = true)
        }
        if (phoneMode && !letsWatsonThrough(lower)) return phone(text, lower)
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
        boxesAndInternet(text, lower)?.let { return it }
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
        if (!curation && !phoneMode && !resourceMode && (lower.startsWith("open ") || lower.startsWith("keep "))) return true
        if (lower.startsWith("go on ")) return true
        return false
    }

    private fun finishAsk(question: String): Reply {
        val app = AiApps.named(question) ?: AiApps.order.first { it.name == lastAi }
        lastAi = app.name
        val body = LoopPunct.stripTerminators(question).replace(Regex("""(?i)^ask\s+${app.name}\s*,?\s*"""), "").trim()
        val cleanedBody = AskRoute.rewrite(body).replace(Regex("""(?i)^ask\s+${app.name}\s*,?\s*"""), "").trim()
        lastPrompt = AiApps.prompt(cleanedBody.ifBlank { folders.currentFolder()?.question.orEmpty() }, folders.currentFolder()?.items?.map { it.title }.orEmpty())
        folders.open(folders.current.ifBlank { body.take(40).ifBlank { "research" } }, body)
        haptic.speech(System.currentTimeMillis())
        return Reply(true, "Asking ${app.name}.", askApp = app.name, prompt = lastPrompt, keepListening = true)
    }

    private fun ask(raw: String, text: String, lower: String): Reply? {
        val app = AskRoute.named(text) ?: AiApps.named(text)
        if ((lower.startsWith("ask ") || AskRoute.isAsk(raw) || AskRoute.isAsk(text)) && app != null) {
            lastAi = app.name
            if (!LoopPunct.hasEndAll(raw) && LoopPunct.normal(raw) != "end all") {
                askCollecting = true
                askBuffer = LoopPunct.stripTerminators(AskRoute.rewrite(raw))
                haptic.speech(System.currentTimeMillis())
                return Reply(true, "Go ahead with the question for ${app.name}, then say end all.", keepListening = true)
            }
            return finishAsk(AskRoute.rewrite(raw))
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

    fun absorbReply(reply: String, clipboardBefore: String = ""): String {
        val usable = AnswerCapture.usable(reply, lastPrompt, clipboardBefore)
            ?: return "I did not get a new answer. I will not save the question or an old clipboard."
        lastReply = usable
        currentDocText = ""
        currentDocTitle = ""
        if (AiApps.limitReached(usable)) return "That app says a limit has been reached. Say next AI to try the next one."
        val found = AiApps.parseReply(usable)
        val folder = folders.currentFolder() ?: folders.open("research")
        found.forEach { item ->
            val body = AnswerCapture.itemText(usable, item.title, item.link)
            folders.add(
                FolderStore.Item(
                    item.title, item.link, body, item.source.ifBlank { lastAi }, FolderStore.stamp(),
                    folder.name, AnswerCapture.subjectOf(item.title, body), FolderStore.typeOf(item.link, item.kind), item.label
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
        if (lower in setOf("curation mode", "curate this list", "sort this lot out", "curate")) {
            curation = true
            curationOffset = 0
            rankedView = ranked()
            rememberSpoken(rankedView)
            return Reply(true, "Curation mode. ${speakItems(rankedView.take(5))}")
        }
        val curationCommand = lower in setOf(
            "what have i got", "next five", "leave curation mode", "critical only", "only audio", "only videos",
            "only documents", "more serious", "shorter ones", "overviews first", "group by topic",
            "sort these into subjects", "make a playlist from the videos"
        ) || lower.startsWith("show my boxes by ") || lower.startsWith("why ") || lower.startsWith("drop ") ||
            lower.startsWith("put ") || (lower.startsWith("keep ") && curation)
        if (!curation && !curationCommand) return null
        if (curationCommand) curation = true
        if (lower == "leave curation mode") {
            curation = false
            return Reply(true, "Left curation mode.")
        }
        if (lower == "what have i got") {
            rankedView = ranked()
            curationOffset = 0
            rememberSpoken(rankedView)
            return Reply(true, speakItems(rankedView.take(5)))
        }
        if (lower == "next five") {
            if (rankedView.isEmpty()) rankedView = ranked()
            curationOffset += 5
            val page = rankedView.drop(curationOffset).take(5)
            rememberSpoken(page)
            lastList = "curation"
            return Reply(true, speakItems(page, curationOffset))
        }
        if (lower == "critical only") return showRanked(ranked(criticalOnly = true))
        if (lower == "only audio") return showRanked(ranked(typeOnly = "audio"))
        if (lower == "only videos") return showRanked(ranked(typeOnly = "video"))
        if (lower == "only documents") return showRanked(ranked(typeOnly = "document"))
        if (lower == "more serious") return showRanked(ranked(serious = true))
        if (lower == "shorter ones") return showRanked(ranked(shorter = true))
        if (lower == "overviews first") return showRanked(ranked(overviews = true))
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
            rankedView = rankedView.filter { it.title != item?.title }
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
            return Reply(true, if (videos.isEmpty()) "There are no videos in this folder." else "Playlist ready with ${videos.size} videos.", playlistVideos = videos.map { "${it.title}\t${it.link.ifBlank { it.title }}" })
        }
        if (lower.startsWith("show my boxes by ")) {
            val by = lower.removePrefix("show my boxes by ").trim()
            val boxes = CurationRank.boxes(folders.currentFolder()?.items.orEmpty(), by)
            return Reply(true, boxes.entries.joinToString(". ") { "${it.key}: ${it.value.joinToString(", ") { item -> item.title }}" })
        }
        return null
    }

    private fun documents(text: String, lower: String): Reply? {
        val items = spokenItems()
        Regex("""(?i)^compare\s+(\S+)\s+with\s+(\S+)""").find(text)?.let {
            compareLeft = (PlaylistName.number(it.groupValues[1]) ?: 1) - 1
            compareRight = (PlaylistName.number(it.groupValues[2]) ?: 2) - 1
            val a = itemText(items, it.groupValues[1])
            val b = itemText(items, it.groupValues[2])
            leftSideText = a
            rightSideText = b
            val theme = Regex("""(?i)focus on\s+(.+)$""").find(text)?.groupValues?.get(1).orEmpty()
            return Reply(true, DocRules.compare(a, b, LoopPunct.stripTerminators(theme)))
        }
        if (lower.startsWith("how do these two differ")) {
            val left = leftSideText.ifBlank { itemText(items, (compareLeft + 1).toString()) }
            val right = rightSideText.ifBlank { itemText(items, (compareRight + 1).toString()) }
            return Reply(true, DocRules.compare(left, right))
        }
        if (lower.startsWith("compare everything on ") || lower.startsWith("compare both sides on ")) {
            val theme = text.substringAfter("on ").trim()
            if (leftSideText.isBlank() || rightSideText.isBlank()) {
                return Reply(true, "Compare two items first, then I can compare both sides.")
            }
            return Reply(true, DocRules.compare(leftSideText, rightSideText, theme))
        }
        if (lower.startsWith("summarise each side first") || lower.startsWith("summarize each side first")) {
            val left = leftSideText.ifBlank { itemText(items, (compareLeft + 1).toString()) }
            val right = rightSideText.ifBlank { itemText(items, (compareRight + 1).toString()) }
            return Reply(true, "First side: ${left.take(180)}. Second side: ${right.take(180)}. ${DocRules.compare(left, right)}")
        }
        if (lower.startsWith("where do they agree on ")) return Reply(true, DocRules.agree(leftSideText.ifBlank { itemText(items, (compareLeft + 1).toString()) }, rightSideText.ifBlank { itemText(items, (compareRight + 1).toString()) }, text.substringAfter("on ")))
        if (lower.startsWith("where do they disagree on ")) return Reply(true, DocRules.disagree(leftSideText.ifBlank { itemText(items, (compareLeft + 1).toString()) }, rightSideText.ifBlank { itemText(items, (compareRight + 1).toString()) }, text.substringAfter("on ")))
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
            return Reply(true, DocRules.chapterSource(joined, chapterAt))
        }
        Regex("""(?i)^add\s+(\S+)\s+to my\s+(.+?)(?:\s+folder)?$""").find(text)?.let {
            val n = PlaylistName.number(it.groupValues[1]) ?: return@let
            val item = items.getOrNull(n - 1) ?: return Reply(true, "There is no item $n.")
            folders.add(item, it.groupValues[2].trim())
            return Reply(true, "Added ${item.title} to ${it.groupValues[2].trim()}.")
        }
        if (lower.startsWith("remove the section on ")) {
            val folder = folders.currentFolder() ?: return Reply(true, "No folder is open.")
            val topic = text.substringAfter("on ").trim()
            val current = currentDocument(folder)
            val index = folder.items.indexOfFirst { it.title == current?.title && it.link == current.link }
            if (current == null || index < 0) return Reply(true, "There is no current document to edit.")
            sectionUndo = index to current
            folders.replaceItem(index, current.copy(text = DocRules.removeSection(current.text.ifBlank { current.title }, topic)))
            return Reply(true, "Removed the section on $topic from ${current.title}. Say undo to put it back.")
        }
        if (lower.startsWith("remove ") || lower.startsWith("take ") && lower.contains(" out")) {
            val n = PlaylistName.number(lower.replace("remove", "").replace("take", "").replace("out", "").trim())
            val chosen = n?.let { spokenItems().getOrNull(it - 1) }
            val index = folders.currentFolder()?.items?.indexOfFirst { it.title == chosen?.title && it.link == chosen.link } ?: ((n ?: 1) - 1)
            val item = if (n != null) folders.remove(index) else null
            lastRemoved = item
            return Reply(true, if (item == null) "There is nothing to remove." else "Removed ${item.title}. Say undo to put it back.")
        }
        if (lower == "undo") {
            val edited = sectionUndo
            if (edited != null) {
                folders.replaceItem(edited.first, edited.second)
                sectionUndo = null
                return Reply(true, "Restored the section.")
            }
            val item = folders.undo()
            return Reply(true, if (item == null) "There is nothing to undo." else "Restored ${item.title}.")
        }
        if (lower.startsWith("rename this as ") || lower.startsWith("call this ")) {
            val name = text.substringAfter("as ").substringAfter("this ").trim()
            folders.rename(name)
            return Reply(true, "Renamed as $name.")
        }
        if (lower == "collect all the links on this page" || lower == "grab all the links") {
            val junk = setOf("home", "menu", "privacy", "cookies", "cookie", "terms", "login", "sign in", "contact", "about")
            val links = resourceList.filter { resource ->
                resource.url.startsWith("http") && resource.title.length >= 4 && resource.title.lowercase() !in junk
            }
            links.forEach { resource ->
                folders.add(
                    FolderStore.Item(
                        resource.title, resource.url, resource.title, "page", FolderStore.stamp(),
                        folders.current, AnswerCapture.subjectOf(resource.title, resource.title), resource.kind, "other"
                    )
                )
            }
            return Reply(true, if (links.isEmpty()) "I found no links on this page." else "Collected ${links.size} links.", collectedLinks = links.map { it.url })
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
                spokenItems().getOrNull((PlaylistName.number(lower.removePrefix("follow lead ").trim()) ?: 1) - 1)
            } else folder?.items?.lastOrNull()
            val source = if (lower.startsWith("follow lead ")) item?.text?.ifBlank { item.title }.orEmpty()
            else currentDocText.ifBlank { item?.text?.ifBlank { item.title } ?: folder?.question.orEmpty() }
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
            val site = uk.pixelinteractor.app.scout.ScoutSites.find(name).firstOrNull()?.domain
            val url = when {
                site != null && topic.isBlank() -> "https://$site"
                site != null -> "https://www.google.com/search?q=${java.net.URLEncoder.encode("site:$site $topic", "UTF-8")}"
                else -> "https://www.google.com/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}"
            }
            return Reply(true, "Opening $name.", openUrl = url)
        }
        if (lower == "what's here" || lower == "whats here" || lower == "resources") {
            resourceMode = true
            resourceOffset = 0
            resourceView = resourceList
            return Reply(true, ResourcePick.counts(resourceList) + " " + speakResources(spokenPage()))
        }
        if (resourceMode && lower == "next") {
            resourceOffset += 5
            return Reply(true, speakResources(spokenPage()))
        }
        if (resourceMode && lower == "previous") {
            resourceOffset = (resourceOffset - 5).coerceAtLeast(0)
            return Reply(true, speakResources(spokenPage()))
        }
        if (resourceMode && lower.startsWith("keep ")) {
            val n = PlaylistName.number(lower.removePrefix("keep ").trim())
            val hit = n?.let { spokenResources().getOrNull(it - 1) }
            if (hit != null) {
                folders.add(FolderStore.Item(hit.title, hit.url, hit.title, "page", FolderStore.stamp(), folders.current, folders.current, hit.kind, "other"))
                return Reply(true, "Kept ${hit.title}.")
            }
        }
        if (lower == "only pdfs") {
            resourceMode = true
            resourceOffset = 0
            resourceView = ResourcePick.filter(resourceList, "document")
            return Reply(true, speakResources(spokenPage()))
        }
        if (lower == "only audio" && resourceList.isNotEmpty()) {
            resourceMode = true
            resourceOffset = 0
            resourceView = ResourcePick.filter(resourceList, "audio")
            return Reply(true, speakResources(spokenPage()))
        }
        if (lower == "only videos" && resourceList.isNotEmpty() && !curation) {
            resourceMode = true
            resourceOffset = 0
            resourceView = ResourcePick.filter(resourceList, "video")
            return Reply(true, speakResources(spokenPage()))
        }
        if (lower == "back to the list") return Reply(true, speakResources(spokenPage()))
        if (lower.startsWith("open ") && (resourceMode || resourceList.isNotEmpty())) {
            val words = text.removePrefix("open ").trim()
            val number = PlaylistName.number(words)
            val pool = spokenResources()
            val hit = if (number != null) pool.getOrNull(number - 1) else ResourcePick.matchTitle(pool, words).singleOrNull()
            if (hit != null) {
                resourceMode = false
                return Reply(true, "Opening ${hit.title}.", openUrl = hit.url)
            }
        }
        return null
    }

    private fun buying(lower: String): Reply? {
        if (lower == "buy this") {
            if (lastPurchaseUrl.isBlank()) return Reply(true, "There is no purchase page open.")
            return Reply(true, "Opening the purchase page. You confirm the payment yourself.", openUrl = lastPurchaseUrl)
        }
        if (lower == "save for later") {
            val title = lastPaidTitle.substringAfter("paid").ifBlank { lastPaidTitle }.ifBlank { currentDocTitle }
            if (title.isNotBlank() && title !in savedBuys) savedBuys += title
            saveBuys()
            return Reply(true, "Saved for later.")
        }
        if (lower == "not now") return Reply(true, "Carrying on.")
        if (lower == "show my saved list") return Reply(true, if (savedBuys.isEmpty()) "Your saved list is empty." else savedBuys.joinToString(", "))
        if (lower == "yes please" && pendingPaywallQuery.isNotBlank()) {
            val query = pendingPaywallQuery
            pendingPaywallQuery = ""
            return Reply(true, "Looking for an open copy.", search = query)
        }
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

    private fun showRanked(items: List<FolderStore.Item>): Reply {
        rankedView = items
        curationOffset = 0
        rememberSpoken(items)
        return Reply(true, speakItems(items.take(5)))
    }

    private fun spokenResources(): List<uk.pixelinteractor.app.research.ResourcePick.Resource> =
        resourceView.ifEmpty { resourceList }

    private fun spokenPage(): List<ResourcePick.Resource> =
        spokenResources().drop(resourceOffset).take(5)

    private fun spokenItems(): List<FolderStore.Item> {
        if (lastSpokenList.isNotEmpty()) return lastSpokenList
        return folders.currentFolder()?.items.orEmpty()
    }

    fun rememberSpoken(items: List<FolderStore.Item>) {
        lastSpokenList = items
    }

    private fun boxesAndInternet(text: String, lower: String): Reply? {
        if (lower in setOf(
                "let's do some work on the internet", "lets do some work on the internet",
                "try the internet", "do some work on the internet", "work on the internet",
                "let's use the internet", "lets use the internet"
            ) || lower.startsWith("try the internet ") || lower.startsWith("work on the internet ")
        ) {
            internetSession = true
            crawlCount = 0
            val topic = text.substringAfter("internet", "").trim().ifBlank {
                folders.currentFolder()?.question.orEmpty().ifBlank { currentDocTitle }
            }
            return if (topic.isBlank()) Reply(true, "Internet session started. Say a topic, then end all.")
            else Reply(true, "Internet session started.", search = topic)
        }
        if (lower == "end internet session" || lower == "leave the internet" || lower == "stop the internet session") {
            internetSession = false
            onwardLinks = emptyList()
            lastList = ""
            return Reply(true, "Internet session ended.")
        }
        if (internetSession && (lower == "keep going" || lower == "go further")) {
            if (crawlCount >= 4) return Reply(true, "I will stop automatic crawling here. Open a link or say follow that lead.")
            crawlCount += 1
            val topic = folders.currentFolder()?.question.orEmpty().ifBlank { lastLeadQuery }
            return Reply(true, "Keeping going.", search = topic.ifBlank { currentDocTitle })
        }
        if (lower == "example wordings" || lower == "what can i say for the boxes" || lower == "box phrases") {
            return Reply(true, boxes.examples())
        }
        Regex("""(?i)^(?:add|put|file|save) (?:this|it) (?:to|in|into) (?:the )?(.+?)(?: box)?$""").find(text)?.let {
            val box = boxes.canonical(it.groupValues[1])
            if (box.isBlank()) return@let
            val title = currentDocTitle.ifBlank { folders.currentFolder()?.items?.lastOrNull()?.title ?: "Saved item" }
            val body = currentDocText.ifBlank { folders.currentFolder()?.items?.lastOrNull()?.text ?: title }
            boxes.add(
                box,
                uk.pixelinteractor.app.research.BoxStore.Item(
                    title, body, currentDocTitle.ifBlank { "page" }, folders.current.ifBlank { title },
                    "saved because you asked to keep it for ${boxes.spokenName(box)}",
                    if (body.length > 800) "heavy" else "light",
                    link = currentDocUrl,
                    mediaKind = if (box == "media") mediaKindOf(currentDocUrl) else "",
                    storage = if (box == "media") "online only" else ""
                )
            )
            return Reply(true, "Added to ${boxes.spokenName(box)}.")
        }
        Regex("""(?i)^(?:list|show|read) (?:the )?(.+?)(?: box)?$""").find(text)?.let {
            val box = boxes.canonical(it.groupValues[1])
            if (box.isBlank() || !lower.contains("box") && box !in setOf("contacts", "tradespeople")) return@let
            val items = boxes.list(box)
            if (box == "media") mediaContext = true
            lastList = "box"
            return Reply(true, if (items.isEmpty()) "${boxes.spokenName(box)} is empty." else items.mapIndexed { i, item -> "${i + 1}. ${item.title}" }.joinToString(". "))
        }
        Regex("""(?i)^(?:curate|sort) (?:the )?(.+?)(?: box)?$""").find(text)?.let {
            val box = boxes.canonical(it.groupValues[1])
            if (box.isBlank()) return@let
            curation = true
            val items = boxes.list(box)
            return Reply(true, "Curation mode for ${boxes.spokenName(box)}. " + items.take(5).mapIndexed { i, item -> "${i + 1}. ${item.title}" }.joinToString(". "))
        }
        Regex("""(?i)^(?:find|get) something for (?:the )?(.+?)(?: box)?$""").find(text)?.let {
            val box = boxes.canonical(it.groupValues[1])
            if (box.isBlank()) return@let
            val topic = folders.currentFolder()?.question.orEmpty().ifBlank { currentDocTitle }
            return Reply(true, "Looking for something for ${boxes.spokenName(box)}.", search = topic.ifBlank { box })
        }
        Regex("""(?i)^move (\S+) from (?:the )?working box to (?:the )?(.+)$""").find(text)?.let {
            val n = PlaylistName.number(it.groupValues[1]) ?: return Reply(true, "Say the number to move.")
            val dest = boxes.canonical(it.groupValues[2])
            val item = boxes.moveWorking(n - 1, dest) ?: return Reply(true, "There is no item $n in the working box.")
            return Reply(true, "Moved ${item.title} to ${boxes.spokenName(dest)}.")
        }
        if (lower == "phone number" || lower == "telephone" || lower == "find a phone number") {
            val number = uk.pixelinteractor.app.research.BoxStore.phoneNumber(currentDocText)
            if (number == null) return Reply(true, "I found no phone number on this page.")
            pendingGuess = "save phone $number"
            return Reply(true, "I found $number on ${currentDocTitle.ifBlank { "this page" }}. Say yes please to save it to contacts.")
        }
        if (lower.startsWith("save phone ")) {
            val number = text.substringAfter("save phone ").trim()
            boxes.add("contacts", uk.pixelinteractor.app.research.BoxStore.Item(number, number, currentDocTitle, folders.current, "found on ${currentDocTitle}", foundAt = currentDocTitle))
            return Reply(true, "Saved $number to contacts, found on ${currentDocTitle.ifBlank { "this page" }}.")
        }
        if (pendingGuess.startsWith("save phone ") && (lower == "yes please" || CommandMatch.yes(text))) {
            val number = pendingGuess.removePrefix("save phone ")
            pendingGuess = ""
            boxes.add("contacts", uk.pixelinteractor.app.research.BoxStore.Item(number, number, currentDocTitle, folders.current, "found on ${currentDocTitle}", foundAt = currentDocTitle))
            return Reply(true, "Saved $number to contacts, found on ${currentDocTitle.ifBlank { "this page" }}.")
        }
        return null
    }

    private fun currentDocument(folder: FolderStore.Folder): FolderStore.Item? {
        if (currentDocTitle.isNotBlank()) {
            folder.items.lastOrNull { it.title == currentDocTitle }?.let { return it }
        }
        return folder.items.lastOrNull()
    }

    private fun letsWatsonThrough(lower: String): Boolean {
        if (lower.startsWith("ask ") || lower == "bring this back" || lower.startsWith("follow ") || lower == "next lead" || lower == "another go") return true
        if (lower in setOf("help", "stop", "back to watson", "end phone navigation", "phone navigation")) return true
        if (lower.startsWith("take this to ") || lower.startsWith("check this with ") || lower == "next ai") return true
        return false
    }

    private fun isPhoneCommand(lower: String): Boolean {
        if (lower in setOf(
                "next", "previous", "go back", "go home", "next control", "previous control",
                "what is this", "where am i", "list controls", "tap", "scroll down", "scroll up"
            )
        ) return true
        return lower.startsWith("open ") || lower.startsWith("tap ") || lower.startsWith("type ")
    }

    fun rememberConsent(host: String, choice: String) {
        if (host.isBlank()) return
        consentBySite[host] = choice
        consentFile.writeText(consentBySite.entries.joinToString("\n") { "${it.key}\t${it.value}" })
    }

    private fun loadBuys() {
        if (!buyFile.exists()) return
        savedBuys.clear()
        savedBuys += buyFile.readLines().map { it.trim() }.filter { it.isNotBlank() }
    }

    private fun saveBuys() {
        buyFile.writeText(savedBuys.joinToString("\n"))
    }

    private fun loadConsent() {
        if (!consentFile.exists()) return
        consentFile.readLines().forEach { line ->
            val parts = line.split("\t")
            if (parts.size == 2) consentBySite[parts[0]] = parts[1]
        }
    }

    var resourceView: List<uk.pixelinteractor.app.research.ResourcePick.Resource> = emptyList()

    private fun speakItems(items: List<FolderStore.Item>, start: Int = 0): String {
        if (items.isEmpty()) return "This folder is empty."
        return items.mapIndexed { i, item -> "${start + i + 1}. ${item.title}, ${item.type}, ${item.label}" }.joinToString(". ")
    }

    private fun speakResources(items: List<ResourcePick.Resource>): String {
        if (items.isEmpty()) return "There is nothing of that kind here."
        return items.take(5).mapIndexed { i, item -> "${resourceOffset + i + 1}. ${item.title}, ${item.kind}" }.joinToString(". ")
    }

    private fun itemText(items: List<FolderStore.Item>, token: String): String {
        val n = PlaylistName.number(token) ?: return ""
        val item = spokenItems().getOrNull(n - 1) ?: items.getOrNull(n - 1) ?: return ""
        return item.text.ifBlank { item.title }
    }
}
