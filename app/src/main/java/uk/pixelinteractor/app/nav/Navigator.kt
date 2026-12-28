package uk.pixelinteractor.app.nav

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import uk.pixelinteractor.app.a11y.TalkBackState
import uk.pixelinteractor.app.a11y.WatsonAccessibilityService
import uk.pixelinteractor.app.haptic.Haptics
import uk.pixelinteractor.app.profile.FieldMatcher
import uk.pixelinteractor.app.profile.KnownDetails
import uk.pixelinteractor.app.speech.BritishTts
import uk.pixelinteractor.app.tasker.TaskerCheck
import uk.pixelinteractor.app.youtube.YouTubeLinks

class Navigator(
    private val context: Context,
    private val tts: BritishTts,
    private val haptics: Haptics,
    private val details: KnownDetails,
    private val setStatus: (String) -> Unit,
    private val onSleepChanged: (Boolean) -> Unit,
    private val phaseTwo: PhaseTwo? = null
) {
    var awake: Boolean = true
        private set
    var sandbox: Boolean = false
        private set
    private var dialog: Dialog = Dialog.IDLE
    private val dictation = StringBuilder()
    private var lastPageMap: String = ""
    private val marks = mutableListOf<String>()
    private var pendingSubmit: Boolean = false
    private var heldStay: Boolean = false

    private enum class Dialog {
        IDLE,
        WAIT_CONFIRM,
        DICTATING,
        WAIT_TERMS,
        WAIT_REPLACE
    }

    fun refreshSandbox() {
        sandbox = TalkBackState.sandboxLikely(context)
    }

    fun greet() {
        refreshSandbox()
        awake = true
        onSleepChanged(true)
        if (sandbox) {
            say("What's the plan? TalkBack looks off, so this is sandbox mode. I will not say the word link. I did not switch TalkBack. You do that yourself.")
            handle(ParsedCommand(ParsedCommand.Kind.WHATS_THE_PLAN))
        } else {
            say("Watson. Listening. TalkBack can stay on. Say interactive mode or quiet mode, what's the plan, or a command.")
        }
        phaseTwo?.onApp("watson opened")
    }

    fun onHeard(raw: String) {
        if (!awake) {
            if (CommandParser.parse(raw).kind == ParsedCommand.Kind.WAKE_UP) {
                handle(ParsedCommand(ParsedCommand.Kind.WAKE_UP))
            }
            return
        }
        haptics.listenStop()
        when (dialog) {
            Dialog.WAIT_CONFIRM -> {
                if (CommandParser.parse(raw).kind == ParsedCommand.Kind.CONFIRMED) {
                    dialog = Dialog.DICTATING
                    dictation.clear()
                    say("Dictating. Say stop dictating when you finish.")
                } else {
                    say("Say confirmed to start dictating.")
                }
                return
            }
            Dialog.DICTATING -> {
                if (CommandParser.parse(raw).kind == ParsedCommand.Kind.STOP_DICTATING) {
                    finishDictation()
                } else {
                    if (dictation.isNotEmpty()) dictation.append(' ')
                    dictation.append(raw.trim())
                    say("Heard. Continue, or say stop dictating.")
                }
                return
            }
            Dialog.WAIT_TERMS -> {
                when (CommandParser.parse(raw).kind) {
                    ParsedCommand.Kind.YES -> {
                        say("I will not click yes on the terms for you. Please confirm the agreement yourself. After that, say submit if you want me to try the submit button.")
                        pendingSubmit = true
                        dialog = Dialog.IDLE
                    }
                    ParsedCommand.Kind.NO -> {
                        say("Staying here. I will not submit.")
                        pendingSubmit = false
                        dialog = Dialog.IDLE
                    }
                    else -> say("This is an agreement. Say yes only if you have decided. I will not click yes on terms for you.")
                }
                return
            }
            Dialog.WAIT_REPLACE -> {
                val parsed = CommandParser.parse(raw)
                val spec = if (parsed.kind == ParsedCommand.Kind.REPLACE_WORD) parsed.argument else raw
                applyReplace(spec)
                dialog = Dialog.IDLE
                return
            }
            Dialog.IDLE -> {
                if (phaseTwo?.noteCapture == true || phaseTwo?.rulesCapture == true) {
                    phaseTwo.handle(CommandParser.parse(raw), raw, WatsonAccessibilityService.instance)
                    return
                }
                handle(CommandParser.parse(raw), raw)
            }
        }
    }

    fun handle(command: ParsedCommand, raw: String = "") {
        refreshSandbox()
        val service = WatsonAccessibilityService.instance
        if (phaseTwo?.intercept(command, raw, service) == true) {
            return
        }
        when (command.kind) {
            ParsedCommand.Kind.GO_TO_SLEEP -> {
                awake = false
                onSleepChanged(false)
                say("Going to sleep. Open Watson, or say wake up, when you want me again.")
            }
            ParsedCommand.Kind.WAKE_UP -> {
                awake = true
                onSleepChanged(true)
                greet()
            }
            ParsedCommand.Kind.APP_SWITCHER -> {
                if (service == null) needService()
                else if (service.openRecents()) say("App switcher.")
                else say("Android refused the app switcher action.")
            }
            ParsedCommand.Kind.WHATS_THE_PLAN -> {
                phaseTwo?.widerPlan(service?.foregroundPackage.orEmpty())
                    ?: plan(service)
            }
            ParsedCommand.Kind.SANDBOX -> {
                if (TalkBackState.isTalkBackOn(context)) {
                    say("Sandbox mode needs TalkBack off. I cannot switch TalkBack off. Turn it off yourself, then say what's the plan.")
                } else {
                    sandbox = true
                    say("What's the plan? Sandbox mode. I will read without saying link.")
                    plan(service)
                }
            }
            ParsedCommand.Kind.BACK_OUT -> {
                if (service?.stayHere == true) say("Staying here.")
                else if (service == null) needService()
                else if (service.goBack()) say("Back.")
                else say("I could not go back.")
            }
            ParsedCommand.Kind.NEXT_ONE -> {
                if (service?.stayHere == true) say("Staying here.")
                else if (phaseTwo?.remindIfUnsaved() == true) {
                    // Reminder spoken. Stay on this item until he saves or says next one again.
                } else if (phaseTwo?.nextInSession(service) == true) {
                    // Research or saved reading advanced.
                } else if (storeAcrobat() && service != null) {
                    say(service.acrobatJump("long jump", sandbox))
                } else if (service == null) needService()
                else say(service.nextLinkOrField(sandbox))
            }
            ParsedCommand.Kind.SKIP_THIS -> {
                if (service?.stayHere == true) say("Staying here.")
                else if (phaseTwo?.remindIfUnsaved() == true) {
                    // Reminder spoken.
                } else if (phaseTwo?.skipInSession() == true) {
                    // Research skip.
                } else if (service == null) needService()
                else say("Skipping. ${service.nextLinkOrField(sandbox)}")
            }
            ParsedCommand.Kind.STAY_HERE -> {
                service?.stayHere = true
                heldStay = true
                say("Staying here.")
            }
            ParsedCommand.Kind.READ_AGAIN -> say(tts.lastSpoken.ifBlank { "Nothing to read again yet." })
            ParsedCommand.Kind.MARK_IT -> {
                val mark = tts.lastSpoken.ifBlank { service?.foregroundPackage ?: "here" }
                marks += mark
                haptics.mark()
                say("Marked.")
                if (service?.stayHere != true) service?.goBack()
            }
            ParsedCommand.Kind.TAKE_ME_HOME -> {
                if (service?.stayHere == true) say("Staying here.")
                else if (service == null) {
                    context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    say("Home.")
                } else if (service.goHome()) say("Home.")
                else say("I could not go home.")
            }
            ParsedCommand.Kind.NEXT_PAGE -> swipeHome(service, next = true)
            ParsedCommand.Kind.PREVIOUS_PAGE -> swipeHome(service, next = false)
            ParsedCommand.Kind.HOME_PAGE -> goHomePage(service, command.argument)
            ParsedCommand.Kind.JUMP_FORWARD -> jump(service, forward = true)
            ParsedCommand.Kind.JUMP_BACK -> jump(service, forward = false)
            ParsedCommand.Kind.MAP_PAGE -> {
                if (service == null) needService()
                else {
                    lastPageMap = service.mapPage(sandbox)
                    say(lastPageMap)
                }
            }
            ParsedCommand.Kind.JUMP_TO_CONTENT -> {
                if (service == null) needService() else say(service.jumpToContent())
            }
            ParsedCommand.Kind.TAP -> {
                if (service == null) needService() else say(service.tapNamed(command.argument, sandbox))
            }
            ParsedCommand.Kind.READ_ONLY -> {
                if (command.argument.contains("journal") || command.argument.contains("journey")) {
                    phaseTwo?.handle(ParsedCommand(ParsedCommand.Kind.DAY_JOURNAL), raw, service)
                } else if (uk.pixelinteractor.app.reading.HandsFreeReading.wantsScreenRead(raw.ifBlank { command.argument }) ||
                    command.argument.contains("this page") || command.argument.contains("on screen")
                ) {
                    phaseTwo?.readScreenAloud(service)
                } else if (service == null) needService()
                else say(service.readOnly(command.argument))
            }
            ParsedCommand.Kind.FILL_FORM -> fillForm(service)
            ParsedCommand.Kind.CONFIRMED -> {
                dialog = Dialog.WAIT_CONFIRM
                say("What do you want to type? Say confirmed to start.")
            }
            ParsedCommand.Kind.STOP_DICTATING -> say("I am not dictating just now.")
            ParsedCommand.Kind.PREVIOUS_TEXT_BOX -> returnToBox(service, null)
            ParsedCommand.Kind.NAMED_TEXT_BOX -> returnToBox(service, command.argument)
            ParsedCommand.Kind.REPLACE_WORD -> applyReplace(command.argument)
            ParsedCommand.Kind.YOUTUBE_SEARCH -> {
                if (phaseTwo?.handle(command, raw.ifBlank { command.argument }, service) != true) {
                    openYouTubeSearch(command.argument)
                }
            }
            ParsedCommand.Kind.YOUTUBE_LINK -> {
                if (phaseTwo?.handle(command, raw.ifBlank { command.argument }, service) != true) {
                    openYouTubeLink(command.argument.ifBlank { raw })
                }
            }
            ParsedCommand.Kind.YOUTUBE_REFUSED ->
                say("I open YouTube searches, videos, and playlists by link only. I do not open History or Library, I do not press YouTube buttons, and I cannot read watch history.")
            ParsedCommand.Kind.REMEMBER -> say(details.remember(command.argument))
            ParsedCommand.Kind.TASKER -> say(TaskerCheck.spokenStatus(context))
            ParsedCommand.Kind.LIST_COMMANDS -> say(commandList())
            ParsedCommand.Kind.LAUNCH_GEMINI -> launchApp(
                listOf("com.google.android.apps.bard", "com.google.android.apps.gemini", "com.google.android.googlequicksearchbox"),
                "Gemini"
            )
            ParsedCommand.Kind.LAUNCH_CHATGPT -> launchApp(listOf("com.openai.chatgpt"), "ChatGPT")
            ParsedCommand.Kind.YES -> {
                if (pendingSubmit) {
                    say("I still will not click yes on terms. Confirm the agreement yourself, then say submit.")
                } else say("Yes.")
            }
            ParsedCommand.Kind.SUBMIT -> submit(service)
            ParsedCommand.Kind.NO -> say("No.")
            ParsedCommand.Kind.UNKNOWN -> {
                if (phaseTwo?.handleCombined(raw.ifBlank { command.argument }, service) == true) {
                    // Combined ask such as a note plus research.
                } else if (phaseTwo?.handle(command, raw.ifBlank { command.argument }, service) == true) {
                    // Phase 2 handled a loose phrase.
                } else if (looksLikeTypingRequest(command.argument)) {
                    dialog = Dialog.WAIT_CONFIRM
                    say("What do you want to type? Say confirmed to start.")
                } else if (looksLikeResearch(command.argument) ||
                    uk.pixelinteractor.app.research.ResearchPhrases.looksLikeResearch(command.argument)
                ) {
                    say("I understood a research request: ${command.argument}.")
                    phaseTwo?.handle(ParsedCommand(ParsedCommand.Kind.RESEARCH, command.argument), raw, service)
                        ?: say("I did not catch a command. Say what can you do.")
                } else if (phaseTwo?.handleLoose(raw.ifBlank { command.argument }) == true) {
                    // Off-topic return or local conversation.
                } else {
                    say("I did not catch a command. Say what can you do.")
                }
            }
            else -> {
                if (phaseTwo?.handle(command, raw, service) != true) {
                    say("I did not catch a command. Say what can you do.")
                }
            }
        }
        if (heldStay && command.kind != ParsedCommand.Kind.STAY_HERE &&
            command.kind != ParsedCommand.Kind.READ_AGAIN
        ) {
            service?.stayHere = false
            heldStay = false
        }
    }

    fun startEditTakeover() {
        dialog = Dialog.WAIT_CONFIRM
        say("What do you want to type? Say confirmed to start.")
    }

    private fun plan(service: WatsonAccessibilityService?) {
        if (service == null) {
            say("Turn on Watson navigator in accessibility settings if you want app switcher, page mapping, and form filling. I can still open YouTube links. ${TaskerCheck.spokenStatus(context)}")
            phaseTwo?.widerPlan("")
            return
        }
        val map = service.mapPage(sandbox)
        lastPageMap = map
        val youtube = service.foregroundPackage.contains("youtube")
        val extra = if (youtube) {
            " YouTube is open. I can open a search, video, or playlist by link. I do not press YouTube buttons."
        } else ""
        val acrobat = if (storeAcrobat()) " Acrobat mode is on." else " Say acrobat mode for long jumps while TalkBack reads."
        say("What's the plan? $map$extra$acrobat")
        if (service.nodes().any { it.editable }) {
            say("If this is a form, say fill the form. For a text box, I can ask what you want to type.")
        }
    }

    private fun fillForm(service: WatsonAccessibilityService?) {
        if (service == null) {
            needService()
            return
        }
        val result = service.fillKnownFields(details)
        repeat(result.filled) { haptics.fieldFilled() }
        val bits = mutableListOf<String>()
        bits += if (result.filled == 0) "I filled no fields." else "I filled ${result.filled} known fields."
        if (result.passwordSeen) bits += "I left the password alone."
        if (result.reachedTerms) {
            dialog = Dialog.WAIT_TERMS
            bits += "I have reached an agreement. ${result.agreementLabel.orEmpty()} I can read it if you ask. I will wait for your own yes. I will never click yes on terms for you."
        } else {
            bits += "For a box I could not fill, I will ask what you want to type."
        }
        say(bits.joinToString(" "))
        if (!result.reachedTerms) {
            startEditTakeover()
        }
    }

    private fun finishDictation() {
        val text = dictation.toString().trim()
        dialog = Dialog.IDLE
        val service = WatsonAccessibilityService.instance
        if (text.isBlank()) {
            say("I heard no text.")
            return
        }
        if (service == null) {
            needService()
            return
        }
        if (service.typeIntoFocused(text)) {
            haptics.fieldFilled()
            say("Typed. ${service.advanceField()}")
            dialog = Dialog.WAIT_CONFIRM
            say("What do you want to type in this box? Say confirmed to start, or a command.")
        } else {
            haptics.error()
            say("The text box refused the edit.")
        }
    }

    private fun returnToBox(service: WatsonAccessibilityService?, name: String?) {
        if (service == null) {
            needService()
            return
        }
        val label = if (name.isNullOrBlank()) service.focusPreviousBox() else service.focusNamedBox(name)
        if (label == null) {
            haptics.error()
            say("I could not return to that text box.")
            return
        }
        say("Going back to $label.")
        dialog = Dialog.WAIT_REPLACE
        say("Say replace, then the old word, then with, then the new word.")
    }

    private fun applyReplace(spec: String) {
        val service = WatsonAccessibilityService.instance
        if (service == null) {
            needService()
            return
        }
        if (service.replaceWord(spec)) {
            haptics.fieldFilled()
        } else {
            haptics.error()
            say("The text box refused the edit.")
        }
    }

    private fun submit(service: WatsonAccessibilityService?) {
        if (service == null) {
            needService()
            return
        }
        if (service.refuseTermsClick() && service.nodes().any { FieldMatcher.isTermsYesButton(it.label) }) {
            dialog = Dialog.WAIT_TERMS
            say("I will not click yes on terms for you.")
            return
        }
        val before = service.foregroundPackage + service.nodes().take(5).joinToString { it.label }
        if (!service.clickSubmitIfSafe()) {
            haptics.error()
            say("I could not press submit. If an agreement is still open, confirm it yourself.")
            return
        }
        say("Submit pressed. Checking whether the page changed.")
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            val after = service.foregroundPackage + service.nodes().take(5).joinToString { it.label }
            if (after != before) {
                haptics.successBig()
                say("The page changed.")
            } else {
                say("I pressed submit, but I cannot yet tell that the page changed.")
            }
        }, 1200)
    }

    private fun swipeHome(service: WatsonAccessibilityService?, next: Boolean) {
        if (service == null) {
            needService()
            return
        }
        if (service.stayHere) {
            say("Staying here.")
            return
        }
        if (service.swipeHome(next)) say(if (next) "Next home page." else "Previous home page.")
        else say("The home screen swipe was refused.")
    }

    private fun goHomePage(service: WatsonAccessibilityService?, argument: String) {
        val target = argument.toIntOrNull()
            ?: when (argument) {
                "one", "1" -> 1
                "two", "2" -> 2
                "three", "3" -> 3
                "four", "4" -> 4
                "five", "5" -> 5
                else -> null
            }
        if (service == null) {
            needService()
            return
        }
        if (target == null) {
            say("Say home page two, or next page.")
            return
        }
        service.goHome()
        say("Going toward home page $target. I move one page at a time, because the launcher does not tell me the page number.")
        if (target > 1) {
            repeat(target - 1) { service.swipeHome(true) }
        }
    }

    private fun jump(service: WatsonAccessibilityService?, forward: Boolean) {
        if (service == null) {
            needService()
            return
        }
        service.jumpPercent(forward)
        say("Jumped five percent. About ${service.documentPercent} percent through, as far as I can tell.")
    }

    private fun openYouTubeSearch(query: String) {
        if (query.isBlank()) {
            say("Say search YouTube for, then the words. I open the search by link. I do not press YouTube buttons.")
            return
        }
        openUrl(YouTubeLinks.searchUrl(query), "Opening a YouTube search by link.")
    }

    private fun openYouTubeLink(raw: String) {
        YouTubeLinks.playlistUrl(raw)?.let {
            openUrl(it, "Opening a YouTube playlist by link.")
            return
        }
        YouTubeLinks.videoUrl(raw)?.let {
            openUrl(it, "Opening a YouTube video by link.")
            return
        }
        val query = raw.removePrefix("play ").trim()
        if (query.isNotBlank() && !query.contains("http")) {
            openYouTubeSearch(query)
            return
        }
        say("Give me a YouTube search, a video link, or a playlist link. I do not press YouTube buttons, and I cannot read watch history.")
    }

    private fun openUrl(url: String, spoken: String) {
        val youtube = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(youtube)
            say(spoken)
        } catch (_: ActivityNotFoundException) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                say(spoken)
            } catch (_: Exception) {
                say("I could not open that link.")
            }
        }
    }

    fun launchApp(packages: List<String>, label: String) {
        for (pkg in packages) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: continue
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            say("Opening $label.")
            return
        }
        say("$label is not installed.")
    }

    fun openAccessibilitySettings() {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun needService() {
        say("Turn on Watson navigator in accessibility settings. On Android 13 and later, a sideloaded app may need Allow restricted settings first.")
    }

    private fun looksLikeTypingRequest(text: String): Boolean {
        return text.contains("type") || text.contains("text box") || text.contains("edit box")
    }

    private fun commandList(): String {
        return "Say interactive mode, continuous mode, what's the plan, app switcher, back out, next one, skip this, stay here, read again, mark it, take me home, next page, jump forward, jump back, map the page, jump to content, fill the form, confirmed, stop dictating, please go back to the previous text box, search YouTube for, acrobat mode, save this, save this position, I'm in trouble with an app, take a note, voice memo, day journal, recommend music, find a good introduction to, I deserve a small break, resume research, this website was really good, TalkBack is back on, follow this link, document map, create a new contact, where should I tap, choose this one, save where we were, carry on with that research, ring Grok, don't ring Grok, follow the plan, recall the pottery list, where do things stand, this week, where does the pottery project stand, I'm lost, list voices, go to sleep, or wake up."
    }

    private fun storeAcrobat(): Boolean {
        return try {
            uk.pixelinteractor.app.store.WatsonStore(context).snapshot().acrobat
        } catch (_: Exception) {
            false
        }
    }

    private fun looksLikeResearch(text: String): Boolean {
        return text.contains("research") || text.contains("introduction") || text.contains("shortlist") ||
            text.contains("accessible") || text.contains("find a")
    }

    private fun say(text: String) {
        val spoken = if (sandbox) {
            text.replace(Regex("\\blinks?\\b", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+"), " ").trim()
        } else text
        setStatus(spoken)
        val music = (context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager).isMusicActive
        val continuous = try {
            val mode = uk.pixelinteractor.app.store.WatsonStore(context).snapshot().watsonMode
            mode == "continuous" || mode == "quiet"
        } catch (_: Exception) {
            false
        }
        val voiced = if (continuous && music && spoken.length < 220) spoken.substringBefore(". ").ifBlank { spoken } else spoken
        tts.speakChunks(uk.pixelinteractor.app.speech.SpeechChunks.split(voiced), interrupt = true)
    }
}
