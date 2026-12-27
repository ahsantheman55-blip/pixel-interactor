package uk.pixelinteractor.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import uk.pixelinteractor.app.a11y.WatsonAccessibilityService
import uk.pixelinteractor.app.haptic.Haptics
import uk.pixelinteractor.app.listen.ListenService
import uk.pixelinteractor.app.nav.Navigator
import uk.pixelinteractor.app.profile.KnownDetails
import uk.pixelinteractor.app.speech.BritishTts
import uk.pixelinteractor.app.speech.VoiceListener

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var tts: BritishTts
    private lateinit var listener: VoiceListener
    private lateinit var navigator: Navigator
    private lateinit var haptics: Haptics
    private var greeted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)
        haptics = Haptics(this)
        tts = BritishTts(this) { maybeListen() }
        navigator = Navigator(
            context = this,
            tts = tts,
            haptics = haptics,
            details = KnownDetails(this),
            setStatus = { text -> runOnUiThread { setStatus(text) } },
            onSleepChanged = { awake -> runOnUiThread { applyAwake(awake) } }
        )
        listener = VoiceListener(
            context = this,
            onHeard = { heard -> runOnUiThread { navigator.onHeard(heard) } }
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

        requestNeededPermissions()
        applyAwake(true)
        tryRaiseSpeech()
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
        }
    }

    override fun onPause() {
        super.onPause()
        // Listening while another app is in front is not reliable. Keep trying only while awake.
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
