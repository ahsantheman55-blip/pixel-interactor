package uk.pixelinteractor.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import uk.pixelinteractor.app.a11y.WatsonAccessibilityService
import uk.pixelinteractor.app.listen.ListenService
import uk.pixelinteractor.app.store.ShortItem

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var shortlistBox: LinearLayout
    private lateinit var shortlistHeading: TextView
    private lateinit var grokKey: EditText
    private var aiPane: AiWebPane? = null
    private var scoutListen: uk.pixelinteractor.app.scout.ScoutListenSession? = null
    private var talk: uk.pixelinteractor.app.talk.TalkController? = null
    private var pageDriver: uk.pixelinteractor.app.talk.PageDriver? = null
    private var lastSpeaking = false
    private var shake: uk.pixelinteractor.app.haptic.ShakeDetector? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)
        shortlistBox = findViewById(R.id.shortlist)
        shortlistHeading = findViewById(R.id.shortlistHeading)
        grokKey = findViewById(R.id.grokKey)
        WatsonSession.ensure(this)
        bindTalk()
        bindScoutListen()
        shake = uk.pixelinteractor.app.haptic.ShakeDetector(this) {
            runOnUiThread {
                talk?.onShake()
            }
        }
        val typedBox = findViewById<EditText>(R.id.typedCommand)
        fun runTyped() {
            val typed = typedBox.text?.toString().orEmpty()
            typedBox.setText("")
            typedBox.clearFocus()
            talk?.hear(typed, spoken = false)
        }
        findViewById<Button>(R.id.runCommand).setOnClickListener { runTyped() }
        findViewById<Button>(R.id.submitRequest).setOnClickListener { talk?.submitRequest() }
        findViewById<Button>(R.id.discardRequest).setOnClickListener { talk?.discardRequest() }
        findViewById<Button>(R.id.interruptSpeech).setOnClickListener { talk?.interruptReading() }
        typedBox.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO) {
                runTyped()
                true
            } else false
        }
        typedBox.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) scoutListen?.pause() else scoutListen?.start()
        }
        findViewById<Button>(R.id.saveOpenAlexKey).setOnClickListener {
            WatsonSession.store.setOpenAlexKey(findViewById<EditText>(R.id.openAlexKey).text?.toString().orEmpty())
            findViewById<EditText>(R.id.openAlexKey).setText("")
            val message = "OpenAlex key saved on this phone."
            setStatus(message)
            WatsonSession.speak(this, message)
        }
        WatsonSession.requestListenPermission = { runOnUiThread { requestMicThenListen() } }
        WatsonSession.launchVoiceSheet = { }
        WatsonSession.statusSink = { text -> runOnUiThread { setStatus(text) } }
        WatsonSession.shortlistSink = { items, visible -> runOnUiThread { renderShortlist(items, visible) } }
        val launchedFrom = callingPackage
            ?: referrer?.host
            ?: intent?.action
            ?: "the launcher"
        WatsonSession.store.recordEvent("launch", "Watson opened from $launchedFrom")

        val sage = uk.pixelinteractor.app.talk.SageSettings
        findViewById<EditText>(R.id.sageHost).setText(sage.host(this))
        findViewById<EditText>(R.id.sagePort).setText(sage.port(this).toString())
        findViewById<EditText>(R.id.sageModel).setText(sage.model(this))
        findViewById<Button>(R.id.saveSage).setOnClickListener {
            val key = findViewById<EditText>(R.id.sageApiKey).text?.toString().orEmpty()
            sage.save(
                this,
                findViewById<EditText>(R.id.sageHost).text?.toString().orEmpty(),
                findViewById<EditText>(R.id.sagePort).text?.toString().orEmpty(),
                findViewById<EditText>(R.id.sageModel).text?.toString().orEmpty(),
                if (key.isBlank()) null else key
            )
            findViewById<EditText>(R.id.sageApiKey).setText("")
            findViewById<EditText>(R.id.sageHost).setText(sage.host(this))
            findViewById<EditText>(R.id.sagePort).setText(sage.port(this).toString())
            val message = "Sage settings saved. Server " + sage.host(this) + ", port " + sage.port(this) + "."
            setStatus(message)
            WatsonSession.speak(this, message)
        }
        findViewById<Button>(R.id.testSage).setOnClickListener {
            setStatus("Checking Sage.")
            Thread {
                val result = uk.pixelinteractor.app.talk.SageClient.check(this)
                val message = when (result) {
                    is uk.pixelinteractor.app.talk.SageClient.Result.Ok ->
                        "Sage is ready" + if (result.content.isNotBlank()) ", serving " + result.content + "." else "."
                    is uk.pixelinteractor.app.talk.SageClient.Result.Unreachable ->
                        uk.pixelinteractor.app.talk.SageClient.UNREACHABLE_SPEECH
                    is uk.pixelinteractor.app.talk.SageClient.Result.Failed -> "Sage answered, but " + result.detail + "."
                }
                runOnUiThread {
                    setStatus(message)
                    WatsonSession.speak(this, message)
                }
            }.start()
        }
        findViewById<Button>(R.id.launchGemini).setOnClickListener {
            WatsonSession.navigator.launchApp(
                listOf("com.google.android.apps.bard", "com.google.android.apps.gemini", "com.google.android.googlequicksearchbox"),
                "Gemini"
            )
        }
        findViewById<Button>(R.id.launchChatgpt).setOnClickListener {
            WatsonSession.navigator.launchApp(listOf("com.openai.chatgpt"), "ChatGPT")
        }
        findViewById<Button>(R.id.openAccessibility).setOnClickListener {
            WatsonSession.navigator.openAccessibilitySettings()
        }
        findViewById<Button>(R.id.saveGrokKey).setOnClickListener {
            WatsonSession.store.setGrokKey(grokKey.text?.toString().orEmpty())
            WatsonSession.store.recordEvent("setting", if (WatsonSession.store.hasGrokKey()) "Grok key saved" else "Grok key cleared")
            grokKey.setText("")
            val message = if (WatsonSession.store.hasGrokKey()) {
                "Grok key saved on this phone. Watson still works without using it."
            } else {
                "Grok key cleared. Watson will reason from saved notes."
            }
            setStatus(message)
            WatsonSession.tts.speak(message)
        }

        requestNeededPermissions()
        if (hasMic()) {
            applyAwake(true)
        } else {
            setStatus("Microphone permission is needed for voice commands.")
        }
        tryRaiseSpeech()
        scheduleStayNudge()
        uk.pixelinteractor.app.talk.WatsonLog.attach(this)
        try {
            uk.pixelinteractor.app.talk.CommandVocab.load(assets.open("watson-1.0-thesaurus.txt").bufferedReader().readText())
        } catch (_: Exception) {
        }
        status.postDelayed({ speakStartupCheck() }, 1500)
    }

    private fun speakStartupCheck() {
        val bits = mutableListOf<String>()
        if (WatsonAccessibilityService.instance == null) bits += "1 accessibility service off"
        if (!hasMic()) bits += "2 microphone permission off"
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) bits += "3 notifications off"
        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        if (Build.VERSION.SDK_INT >= 23 && !pm.isIgnoringBatteryOptimizations(packageName)) bits += "4 battery not Unrestricted"
        val grok = try {
            packageManager.getLaunchIntentForPackage("ai.x.grok") != null
        } catch (_: Exception) {
            false
        }
        if (!grok) bits += "5 Grok not installed"
        if (bits.isNotEmpty()) {
            val message = bits.joinToString(". ")
            setStatus(message)
            WatsonSession.speak(this, message)
        }
    }

    private fun scheduleStayNudge() {
        status.postDelayed({
            if (WatsonSession.ready && WatsonSession.navigator.awake && WatsonSession.store.snapshot().stayNudge) {
                val message = "Would you like to stay?"
                setStatus(message)
                WatsonSession.tts.speak(message)
            }
            scheduleStayNudge()
        }, 30 * 60 * 1000L)
    }

    override fun onResume() {
        super.onResume()
        WatsonSession.watsonInForeground = true
        WatsonSession.ensure(this)
        WatsonSession.statusSink = { text -> runOnUiThread { setStatus(text) } }
        WatsonSession.shortlistSink = { items, visible -> runOnUiThread { renderShortlist(items, visible) } }
        if (hasMic()) {
            applyAwake(true)
            setStatus("Watson is listening.")
            scoutListen?.start()
            WatsonAccessibilityService.instance?.onEditableFocused = null
        }
        if (WatsonSession.keepListening) {
            WatsonSession.keepListening = false
            talk?.clearBackgroundListen()
            if (WatsonSession.ready) WatsonSession.haptics.backInWatson()
        }
        shake?.start()
    }

    override fun onPause() {
        super.onPause()
        WatsonSession.watsonInForeground = false
        if (!WatsonSession.keepListening && talk?.keepListening != true) scoutListen?.pause()
        if (!WatsonSession.keepListening && talk?.keepListening != true) shake?.stop()
    }

    override fun onDestroy() {
        scoutListen?.pause()
        scoutListen = null
        WatsonSession.statusSink = null
        WatsonSession.shortlistSink = null
        super.onDestroy()
    }

    private fun applyAwake(awake: Boolean) {
        if (awake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (hasMic()) {
                ContextCompat.startForegroundService(this, Intent(this, ListenService::class.java))
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WatsonSession.listener.stop()
            startService(Intent(this, ListenService::class.java).setAction(ListenService.sleepAction(packageName)))
        }
    }

    private fun bindAiPane() {
        val aiWeb = findViewById<android.webkit.WebView>(R.id.pageWeb) ?: return
        val pane = aiPane ?: AiWebPane(
            webView = aiWeb,
            onReady = { _ ->
                WatsonSession.embeddedOpen = true
                val site = WatsonSession.store.snapshot().lastPlace.ifBlank { "this site" }
                val spoken = if (WatsonSession.embeddedPrompt.isBlank()) {
                    "Opened $site. Say read this page when you want it read."
                } else {
                    "Ready on $site. Focus is on the input box and your question is copied. Use TalkBack to submit, then say capture when the reply is ready."
                }
                WatsonSession.speak(this, spoken)
            },
            onBlocked = { url ->
                WatsonSession.embeddedOpen = false
                aiPane?.hide()
                WatsonSession.phaseTwo.fallbackAiToChrome(url)
            }
        ).also {
            it.prepare()
            aiPane = it
        }
        WatsonSession.openEmbedded = { url, site, prompt ->
            runOnUiThread {
                WatsonSession.embeddedPrompt = prompt
                WatsonSession.store.update { it.copy(lastPlace = site) }
                pane.open(url, prompt)
            }
        }
        WatsonSession.playYoutube = { videoId, start ->
            runOnUiThread { pane.openYoutube(videoId, start) }
        }
        WatsonSession.playbackSeconds = { pane.playbackSeconds }
        WatsonSession.captureEmbedded = { done -> runOnUiThread { pane.captureReply(done) } }
        WatsonSession.hideEmbedded = {
            runOnUiThread {
                pane.hide()
                WatsonSession.embeddedOpen = false
            }
        }
    }

    private fun setStatus(text: String) {
        status.text = text
        status.contentDescription = text
    }

    private fun renderShortlist(items: List<ShortItem>, visible: Boolean) {
        shortlistBox.removeAllViews()
        if (!visible || items.isEmpty()) {
            shortlistHeading.visibility = android.view.View.GONE
            shortlistBox.visibility = android.view.View.GONE
            return
        }
        shortlistHeading.visibility = android.view.View.VISIBLE
        shortlistBox.visibility = android.view.View.VISIBLE
        items.forEachIndexed { index, item ->
            val row = TextView(this)
            val line = "${index + 1}. ${item.title}. ${item.summary}"
            row.text = line
            row.contentDescription = line
            row.setTextColor(0xFFF4F1E8.toInt())
            row.textSize = 20f
            row.setPadding(0, 12, 0, 12)
            row.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
            shortlistBox.addView(row)
        }
    }

    private fun tryRaiseSpeech() {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        try {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, max, 0)
        } catch (_: Exception) {
        }
        // Leave TalkBack's accessibility volume alone. Watson speaks on the media stream.
    }

    private fun bindTalk() {
        val web = findViewById<android.webkit.WebView>(R.id.pageWeb)
        lateinit var controller: uk.pixelinteractor.app.talk.TalkController
        val driver = uk.pixelinteractor.app.talk.PageDriver(
            web,
            onPage = { snap -> runOnUiThread { controller.onPage(snap) } },
            onError = { message -> runOnUiThread { controller.onLoadError(message) } },
            onExternal = { url -> runOnUiThread { controller.onExternal(url) } }
        )
        driver.prepare()
        pageDriver = driver
        controller = uk.pixelinteractor.app.talk.TalkController(
            context = this,
            driver = driver,
            notes = uk.pixelinteractor.app.talk.TalkNotes(java.io.File(filesDir, "watson_notes.txt")),
            rules = uk.pixelinteractor.app.research.RuleBook(java.io.File(filesDir, "watson_rules.json")),
            speak = { text ->
                setStatus(text)
                WatsonSession.speak(this, text, interrupt = false)
            },
            stopSpeech = { WatsonSession.tts.stop() },
            background = { block -> Thread(block).start() },
            openAlexKey = { WatsonSession.store.openAlexKey() },
            onBusy = { busy -> runOnUiThread { scoutListen?.pending(busy) } }
        )
        controller.statusOnly = { text -> runOnUiThread { setStatus(text) } }
        controller.onDictating = { active -> runOnUiThread { scoutListen?.setDictating(active) } }
        controller.onKeepListening = { keep ->
            WatsonSession.keepListening = keep
        }
        controller.launchApp = { pkg ->
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch == null) false
            else {
                startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }
        }
        controller.bringWatson = {
            try {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK))
                if (WatsonSession.ready) WatsonSession.haptics.mark()
                true
            } catch (_: Exception) {
                setStatus("I could not bring Watson forward. Tap the Watson notification to return.")
                false
            }
        }
        controller.clipboard = { text ->
            val clip = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clip.setPrimaryClip(android.content.ClipData.newPlainText("Watson prompt", text))
        }
        controller.readClipboard = {
            val clip = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clip.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        }
        controller.onHaptic = { kind ->
            if (WatsonSession.ready) when (kind) {
                "pulse" -> WatsonSession.haptics.pausePulse()
                "tick" -> WatsonSession.haptics.stillListening()
                "sent" -> WatsonSession.haptics.questionSent()
                "answer" -> WatsonSession.haptics.answerReady()
                "back" -> WatsonSession.haptics.backInWatson()
                "progress" -> WatsonSession.haptics.progress()
                "unsure" -> WatsonSession.haptics.unsure()
                else -> if (kind.startsWith("control:")) WatsonSession.haptics.control(kind.removePrefix("control:"))
            }
        }
        controller.shareFile = { file ->
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, file.readText())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "Share today's research"))
        }
        talk = controller
    }

    private fun bindScoutListen() {
        scoutListen = uk.pixelinteractor.app.scout.ScoutListenSession(
            context = this,
            onSend = { heard -> runOnUiThread { handleHeard(heard) } },
            onSpeak = { text -> runOnUiThread { WatsonSession.speak(this, text, interrupt = false) } },
            onStatus = { text -> runOnUiThread { setStatus(text) } },
            onHaptic = { if (WatsonSession.ready) WatsonSession.haptics.listenStart() },
            lastSpoken = { if (WatsonSession.ready) WatsonSession.tts.lastSpoken else "" },
            commandOrTrigger = { text ->
                val command = uk.pixelinteractor.app.talk.TalkCommands.parse(text)
                command.kind != uk.pixelinteractor.app.talk.TalkCommands.Kind.RESEARCH ||
                    uk.pixelinteractor.app.scout.ScoutGate.acceptsSpoken(text, false)
            },
            onPartial = { runOnUiThread { talk?.noteSpeech(System.currentTimeMillis()) } }
        )
        status.post(object : Runnable {
            override fun run() {
                val speaking = WatsonSession.ready && WatsonSession.tts.speaking
                if (speaking != lastSpeaking) {
                    lastSpeaking = speaking
                    scoutListen?.speaking(speaking, talk?.readingDocument == true)
                    if (!speaking) talk?.onSpeechIdle()
                }
                talk?.tickHaptics(System.currentTimeMillis())
                status.postDelayed(this, 200)
            }
        })
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_HEADSETHOOK ||
            keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            keyCode == android.view.KeyEvent.KEYCODE_MEDIA_STOP
        ) {
            if (WatsonSession.ready && WatsonSession.tts.speaking) {
                talk?.interruptReading()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun handleHeard(raw: String) {
        if (WatsonSession.ready && WatsonSession.tts.speaking) {
            if (uk.pixelinteractor.app.scout.LoopPunct.isInterrupt(raw) &&
                !uk.pixelinteractor.app.scout.ScoutListenMachine.matchesLastSpoken(raw, WatsonSession.tts.lastSpoken)
            ) {
                talk?.interruptReading()
                return
            }
            if (scoutListen?.machine()?.dictating != true) return
        }
        val sleep = uk.pixelinteractor.app.scout.ScoutListenMachine.sleepPhrase(raw)
        if (sleep) {
            if (scoutListen?.machine()?.sleeping == true) {
                setStatus("Ignored")
                return
            }
            scoutListen?.machine()?.sleep(System.currentTimeMillis())
            WatsonSession.speak(this, "Going to sleep. Say wake up Dr Watson when you want me.")
            return
        }
        if (scoutListen?.machine()?.sleeping == true) {
            val (woke, rest) = uk.pixelinteractor.app.scout.ScoutListenMachine.wakePhrase(raw)
            if (!woke) {
                setStatus("Ignored")
                return
            }
            scoutListen?.machine()?.wake()
            val pkg = uk.pixelinteractor.app.a11y.WatsonAccessibilityService.instance?.foregroundPackage.orEmpty()
            val place = try {
                if (pkg.isBlank()) "" else packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                ""
            }
            WatsonSession.speak(this, if (place.isBlank()) "I'm awake." else "I'm awake. You are in $place.")
            talk?.expectReply()
            if (rest.isNotBlank() && rest != "back please" && rest != "back") talk?.hear(rest, spoken = true)
            return
        }
        val (greeted, rest) = uk.pixelinteractor.app.scout.ScoutListenMachine.greeting(raw)
        if (greeted && rest.isBlank()) {
            WatsonSession.speak(this, "Hello, Watson")
            talk?.expectReply()
            return
        }
        talk?.hear(if (greeted) rest else raw, spoken = true)
    }

    private fun speakListenFailure(reason: String) {
        val message = uk.pixelinteractor.app.speech.SpeechListenPolicy.failureMessage(reason)
        setStatus(message)
        WatsonSession.speak(this, message)
    }

    private fun requestMicThenListen() {
        requestNeededPermissions()
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) needed += Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT <= 32) needed += Manifest.permission.READ_EXTERNAL_STORAGE
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 21)
        }
    }

    private fun hasMic(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasMic()) {
            applyAwake(true)
            setStatus("Watson is listening.")
            scoutListen?.start()
        } else {
            setStatus("Microphone permission is needed.")
        }
    }
}
