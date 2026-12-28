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
    private var greeted = false
    private var aiPane: AiWebPane? = null
    private var holdSession: uk.pixelinteractor.app.speech.HoldToTalkSession? = null
    private var holdListening = false
    private var talk: uk.pixelinteractor.app.talk.TalkController? = null
    private var pageDriver: uk.pixelinteractor.app.talk.PageDriver? = null
    private val voiceSheet = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        when {
            result.resultCode == RESULT_CANCELED -> speakListenFailure("cancelled")
            result.resultCode != RESULT_OK -> speakListenFailure("server")
            else -> {
                val heard = uk.pixelinteractor.app.speech.VoiceSheet.firstResult(result.data)
                if (heard.isBlank()) speakListenFailure("no-match")
                else talk?.hear(heard)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)
        shortlistBox = findViewById(R.id.shortlist)
        shortlistHeading = findViewById(R.id.shortlistHeading)
        grokKey = findViewById(R.id.grokKey)
        WatsonSession.ensure(this)
        bindTalk()
        bindHoldToTalk()
        findViewById<Button>(R.id.googleVoiceSheet).setOnClickListener { startGoogleVoiceSheet() }
        findViewById<Button>(R.id.runCommand).setOnClickListener {
            val typed = findViewById<EditText>(R.id.typedCommand).text?.toString().orEmpty()
            talk?.hear(typed)
        }
        WatsonSession.requestListenPermission = { runOnUiThread { requestMicThenListen() } }
        WatsonSession.launchVoiceSheet = { runOnUiThread { openVoiceSheet() } }
        WatsonSession.statusSink = { text -> runOnUiThread { setStatus(text) } }
        WatsonSession.shortlistSink = { items, visible -> runOnUiThread { renderShortlist(items, visible) } }
        val launchedFrom = callingPackage
            ?: referrer?.host
            ?: intent?.action
            ?: "the launcher"
        WatsonSession.store.recordEvent("launch", "Watson opened from $launchedFrom")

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
            if (!greeted && hasMic()) {
                greeted = true
                val ready = "Watson is ready. Talk to Watson, then speak."
                setStatus(ready)
                WatsonSession.tts.speak(ready)
            }
            WatsonAccessibilityService.instance?.onEditableFocused = { _, password ->
                if (!password && WatsonSession.navigator.awake) {
                    runOnUiThread { WatsonSession.navigator.startEditTakeover() }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        WatsonSession.watsonInForeground = false
        holdListening = false
        holdSession?.pause()
    }

    override fun onDestroy() {
        holdSession?.destroy()
        holdSession = null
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
            onError = { message -> runOnUiThread { controller.onLoadError(message) } }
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
                WatsonSession.speak(this, text)
            },
            stopSpeech = { WatsonSession.tts.stop() },
            background = { block -> Thread(block).start() }
        )
        talk = controller
    }

    private fun bindHoldToTalk() {
        val button = findViewById<uk.pixelinteractor.app.speech.HoldToTalkButton>(R.id.listenButton)
        holdSession = uk.pixelinteractor.app.speech.HoldToTalkSession(this) { effect ->
            runOnUiThread { handleHoldEffect(effect) }
        }
        button.onHoldStart = { beginHold(toggle = false) }
        button.onHoldEnd = { endHold() }
        button.onToggle = { toggleHold() }
    }

    private fun beginHold(toggle: Boolean) {
        if (WatsonSession.ready) WatsonSession.tts.stop()
        if (!hasMic()) {
            speakListenFailure("permission")
            requestMicThenListen()
            return
        }
        holdListening = true
        setStatus("Listening")
        applyAwake(true)
        if (WatsonSession.ready) WatsonSession.navigator.wakeForListen()
        if (toggle) holdSession?.toggle() else holdSession?.press()
    }

    private fun endHold() {
        if (!holdListening) return
        holdSession?.release()
    }

    private fun toggleHold() {
        if (!hasMic()) {
            speakListenFailure("permission")
            requestMicThenListen()
            return
        }
        if (!holdListening) {
            beginHold(toggle = true)
        } else {
            holdSession?.toggle()
        }
    }

    private fun handleHoldEffect(effect: uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect) {
        when (effect) {
            uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.ReadyCue -> {
                if (WatsonSession.ready) WatsonSession.haptics.holdReady()
                uk.pixelinteractor.app.speech.Chime.ready()
            }
            uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.ReleaseCue -> {
                if (WatsonSession.ready) WatsonSession.haptics.holdRelease()
            }
            is uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Send -> {
                holdListening = false
                setStatus("Heard")
                talk?.hear(effect.text)
            }
            is uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Speak -> {
                holdListening = false
                setStatus(effect.message)
                WatsonSession.speak(this, effect.message)
            }
            uk.pixelinteractor.app.speech.HoldToTalkMachine.Effect.Cancel -> {
                holdListening = false
            }
            else -> {}
        }
    }

    private fun startGoogleVoiceSheet() {
        if (WatsonSession.ready) WatsonSession.tts.stop()
        if (!hasMic()) {
            speakListenFailure("permission")
            requestMicThenListen()
            return
        }
        setStatus("Listening")
        applyAwake(true)
        openVoiceSheet()
    }

    private fun openVoiceSheet() {
        if (!uk.pixelinteractor.app.speech.VoiceSheet.available(packageManager)) {
            speakListenFailure("no-recognizer")
            return
        }
        try {
            voiceSheet.launch(uk.pixelinteractor.app.speech.VoiceSheet.intent())
        } catch (_: Exception) {
            speakListenFailure("no-recognizer")
        }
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
        if (hasMic() && WatsonSession.navigator.awake) {
            applyAwake(true)
            greeted = true
            WatsonSession.tts.speak("Watson is ready. Talk to Watson, then speak.")
        } else {
            speakListenFailure("permission")
        }
    }
}
