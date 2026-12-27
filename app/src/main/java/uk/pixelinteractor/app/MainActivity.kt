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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import uk.pixelinteractor.app.a11y.TalkBackState
import uk.pixelinteractor.app.a11y.WatsonAccessibilityService
import uk.pixelinteractor.app.haptic.Haptics
import uk.pixelinteractor.app.listen.ListenService
import uk.pixelinteractor.app.nav.Navigator
import uk.pixelinteractor.app.nav.PhaseTwo
import uk.pixelinteractor.app.profile.KnownDetails
import uk.pixelinteractor.app.speech.BritishTts
import uk.pixelinteractor.app.speech.VoiceListener
import uk.pixelinteractor.app.store.ShortItem
import uk.pixelinteractor.app.store.WatsonStore

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var shortlistBox: LinearLayout
    private lateinit var shortlistHeading: TextView
    private lateinit var grokKey: EditText
    private lateinit var tts: BritishTts
    private lateinit var listener: VoiceListener
    private lateinit var navigator: Navigator
    private lateinit var haptics: Haptics
    private lateinit var store: WatsonStore
    private var greeted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)
        shortlistBox = findViewById(R.id.shortlist)
        shortlistHeading = findViewById(R.id.shortlistHeading)
        grokKey = findViewById(R.id.grokKey)
        haptics = Haptics(this)
        store = WatsonStore(this)
        val launchedFrom = callingPackage
            ?: referrer?.host
            ?: intent?.action
            ?: "the launcher"
        store.recordEvent("launch", "Watson opened from $launchedFrom")
        tts = BritishTts(this) { maybeListen() }
        lateinit var phaseTwo: PhaseTwo
        navigator = Navigator(
            context = this,
            tts = tts,
            haptics = haptics,
            details = KnownDetails(this),
            setStatus = { text -> runOnUiThread { setStatus(text) } },
            onSleepChanged = { awake -> runOnUiThread { applyAwake(awake) } },
            phaseTwo = null
        )
        phaseTwo = PhaseTwo(
            context = this,
            store = store,
            tts = tts,
            say = { text -> runOnUiThread { speakFromPhaseTwo(text) } },
            sandbox = { navigator.sandbox || TalkBackState.sandboxLikely(this) },
            showShortlist = { items, visible -> runOnUiThread { renderShortlist(items, visible) } },
            openUrl = { url, spoken -> runOnUiThread { openAnyUrl(url, spoken) } }
        )
        navigator = Navigator(
            context = this,
            tts = tts,
            haptics = haptics,
            details = KnownDetails(this),
            setStatus = { text -> runOnUiThread { setStatus(text) } },
            onSleepChanged = { awake -> runOnUiThread { applyAwake(awake) } },
            phaseTwo = phaseTwo
        )
        listener = VoiceListener(
            context = this,
            onHeard = { heard -> runOnUiThread { navigator.onHeard(heard) } },
            canListen = { navigator.awake && !tts.speaking }
        )

        findViewById<Button>(R.id.launchGemini).setOnClickListener {
            navigator.launchApp(
                listOf("com.google.android.apps.bard", "com.google.android.apps.gemini", "com.google.android.googlequicksearchbox"),
                "Gemini"
            )
        }
        findViewById<Button>(R.id.launchChatgpt).setOnClickListener {
            navigator.launchApp(listOf("com.openai.chatgpt"), "ChatGPT")
        }
        findViewById<Button>(R.id.openAccessibility).setOnClickListener {
            navigator.openAccessibilitySettings()
        }
        findViewById<Button>(R.id.saveGrokKey).setOnClickListener {
            store.setGrokKey(grokKey.text?.toString().orEmpty())
            store.recordEvent("setting", if (store.hasGrokKey()) "Grok key saved" else "Grok key cleared")
            grokKey.setText("")
            val message = if (store.hasGrokKey()) {
                "Grok key saved on this phone. Watson still works without using it."
            } else {
                "Grok key cleared. Watson will reason from saved notes."
            }
            setStatus(message)
            tts.speak(message)
        }

        requestNeededPermissions()
        applyAwake(true)
        tryRaiseSpeech()
        scheduleStayNudge()
    }

    private fun scheduleStayNudge() {
        status.postDelayed({
            if (navigator.awake && store.snapshot().stayNudge) {
                val message = "Would you like to stay?"
                setStatus(message)
                tts.speak(message)
            }
            scheduleStayNudge()
        }, 30 * 60 * 1000L)
    }

    override fun onResume() {
        super.onResume()
        if (navigator.awake) {
            applyAwake(true)
            if (!greeted && hasMic()) {
                greeted = true
                navigator.greet()
            } else {
                maybeListen()
            }
            WatsonAccessibilityService.instance?.onEditableFocused = { _, password ->
                if (!password && navigator.awake) {
                    runOnUiThread { navigator.startEditTakeover() }
                }
            }
            WatsonAccessibilityService.instance?.onAppChanged = { pkg ->
                store.update { it.copy(lastApp = pkg) }
                if (pkg.isNotBlank()) store.recordEvent("navigation", pkg)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (navigator.awake && hasMic()) {
            listener.start()
        }
    }

    override fun onDestroy() {
        listener.destroy()
        tts.shutdown()
        super.onDestroy()
    }

    private fun maybeListen() {
        if (!navigator.awake || tts.speaking || !hasMic()) return
        haptics.listenStart()
        listener.start()
    }

    private fun applyAwake(awake: Boolean) {
        if (awake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            ContextCompat.startForegroundService(this, Intent(this, ListenService::class.java))
            maybeListen()
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            listener.stop()
            startService(Intent(this, ListenService::class.java).setAction(ListenService.ACTION_SLEEP))
        }
    }

    private fun setStatus(text: String) {
        status.text = text
        status.contentDescription = text
    }

    private fun speakFromPhaseTwo(text: String) {
        val spoken = if (navigator.sandbox) {
            text.replace(Regex("\\blinks?\\b", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+"), " ").trim()
        } else text
        setStatus(spoken)
        val music = (getSystemService(AUDIO_SERVICE) as AudioManager).isMusicActive
        val continuous = store.snapshot().watsonMode == "continuous"
        val voiced = if (continuous && music) spoken.substringBefore(". ").ifBlank { spoken }.take(180) else spoken
        tts.speak(voiced)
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

    private fun openAnyUrl(url: String, spoken: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            speakFromPhaseTwo(spoken)
            store.addTrail(url)
            store.recordEvent("navigation", url)
        } catch (_: Exception) {
            speakFromPhaseTwo("I could not open that address.")
        }
    }

    private fun tryRaiseSpeech() {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        try {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, max, 0)
        } catch (_: Exception) {
            // Android may refuse. The note tells the truth about volume.
        }
        try {
            val accessMax = audio.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)
            val lowered = (accessMax / 3).coerceAtLeast(0)
            audio.setStreamVolume(AudioManager.STREAM_ACCESSIBILITY, lowered, 0)
        } catch (_: Exception) {
            setStatus("Android refused to lower TalkBack volume. Watson speech is still on.")
        }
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
        if (hasMic() && navigator.awake) {
            greeted = true
            navigator.greet()
        } else {
            setStatus("Microphone permission is needed for voice commands.")
        }
    }
}
