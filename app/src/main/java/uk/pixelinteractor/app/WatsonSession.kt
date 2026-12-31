package uk.pixelinteractor.app

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import uk.pixelinteractor.app.a11y.TalkBackState
import uk.pixelinteractor.app.a11y.WatsonAccessibilityService
import uk.pixelinteractor.app.haptic.Haptics
import uk.pixelinteractor.app.nav.Navigator
import uk.pixelinteractor.app.nav.PhaseTwo
import uk.pixelinteractor.app.profile.KnownDetails
import uk.pixelinteractor.app.speech.BritishTts
import uk.pixelinteractor.app.speech.VoiceListener
import uk.pixelinteractor.app.store.ShortItem
import uk.pixelinteractor.app.store.WatsonStore

/**
 * Process-wide Watson runtime so listening and deployment loops can continue
 * while another app is in front. TalkBack is never switched off.
 */
object WatsonSession {
    private val main = Handler(Looper.getMainLooper())
    lateinit var store: WatsonStore
        private set
    lateinit var tts: BritishTts
        private set
    lateinit var navigator: Navigator
        private set
    lateinit var phaseTwo: PhaseTwo
        private set
    lateinit var listener: VoiceListener
        private set
    lateinit var haptics: Haptics
        private set
    @Volatile var ready: Boolean = false
        private set
    var statusSink: ((String) -> Unit)? = null
    var shortlistSink: ((List<ShortItem>, Boolean) -> Unit)? = null
    @Volatile var watsonInForeground: Boolean = false
    @Volatile var keepListening: Boolean = false
    var openEmbedded: ((String, String, String) -> Unit)? = null
    var captureEmbedded: (((String) -> Unit) -> Unit)? = null
    var hideEmbedded: (() -> Unit)? = null
    @Volatile var embeddedOpen: Boolean = false
    @Volatile var forceChrome: Boolean = false
    @Volatile var embeddedPrompt: String = ""
    var playYoutube: ((String, Int) -> Unit)? = null
    var playbackSeconds: (() -> Int)? = null
    var requestListenPermission: (() -> Unit)? = null
    var launchVoiceSheet: (() -> Unit)? = null

    @Synchronized
    fun ensure(context: Context) {
        if (ready) return
        val app = context.applicationContext
        store = WatsonStore(app)
        haptics = Haptics(app)
        tts = BritishTts(
            app,
            onIdle = { },
            onSpeakStart = { }
        )
        lateinit var createdPhase: PhaseTwo
        navigator = Navigator(
            context = app,
            tts = tts,
            haptics = haptics,
            details = KnownDetails(app),
            setStatus = { text -> main.post { statusSink?.invoke(text) } },
            onSleepChanged = { },
            phaseTwo = null
        )
        createdPhase = PhaseTwo(
            context = app,
            store = store,
            tts = tts,
            say = { text -> main.post { speak(app, text, interrupt = true) } },
            sandbox = { navigator.sandbox || TalkBackState.sandboxLikely(app) },
            showShortlist = { items, visible -> main.post { shortlistSink?.invoke(items, visible) } },
            openUrl = { url, spoken -> main.post { openUrl(app, url, spoken) } },
            sayMore = { text -> main.post { speak(app, text, interrupt = false) } }
        )
        phaseTwo = createdPhase
        navigator = Navigator(
            context = app,
            tts = tts,
            haptics = haptics,
            details = KnownDetails(app),
            setStatus = { text -> main.post { statusSink?.invoke(text) } },
            onSleepChanged = { awake ->
                if (!awake) listener.stop()
            },
            phaseTwo = createdPhase
        )
        listener = VoiceListener(
            context = app,
            onHeard = { heard ->
                main.post {
                    tts.stop()
                    navigator.onHeard(heard)
                }
            },
            onFailed = { code -> main.post { explainListenFailure(app, code) } },
            onRecovered = {
                listenFailures = 0
                explainedListen = false
            },
            canListen = { navigator.awake && !tts.speaking }
        )
        WatsonAccessibilityService.instance?.onLearnedControl = { label, viewId ->
            // Bound again from TalkController when learning starts.
        }
        WatsonAccessibilityService.instance?.onAppChanged = { pkg ->
            store.update { it.copy(lastApp = pkg) }
            if (pkg.isNotBlank()) {
                store.recordEvent("navigation", pkg)
                phaseTwo.trackOpenApp(pkg)
            }
        }
        ready = true
    }

    fun maybeListen() {
        // 0.8.9 listens only while Hold to talk is held, or in toggle mode.
    }

    fun forceListen() {
        if (!ready) return
        tts.stop()
        navigator.wakeForListen()
        launchVoiceSheet?.invoke()
    }

    private var listenFailures = 0
    private var explainedListen = false

    private fun explainListenFailure(context: Context, code: Int) {
        listenFailures++
        if (uk.pixelinteractor.app.speech.SpeechErrors.shouldPromptRetry(code) || code == -1) {
            speak(context, "Didn't catch that. Hold to talk and try again.")
            return
        }
        if (explainedListen) return
        explainedListen = true
        val cause = uk.pixelinteractor.app.speech.SpeechErrors.humanName(code)
        speak(context, "Speech recognition hit a $cause. Hold to talk and try again.")
    }

    fun speak(context: Context, text: String, interrupt: Boolean = true) {
        val spoken = if (navigator.sandbox) {
            text.replace(Regex("\\blinks?\\b", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+"), " ").trim()
        } else text
        statusSink?.invoke(spoken)
        val music = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive
        val quiet = store.snapshot().watsonMode == "quiet" || store.snapshot().watsonMode == "continuous"
        val voiced = if (quiet && music && spoken.length < 220) spoken.substringBefore(". ").ifBlank { spoken } else spoken
        tts.speakChunks(uk.pixelinteractor.app.speech.SpeechChunks.split(voiced, 3500), interrupt)
    }

    fun openUrl(context: Context, url: String, spoken: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            speak(context, spoken)
            store.addTrail(url)
            store.recordEvent("navigation", url)
        } catch (_: Exception) {
            speak(context, "I could not open that address.")
        }
    }
}
