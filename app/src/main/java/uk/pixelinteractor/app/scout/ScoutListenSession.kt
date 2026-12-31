package uk.pixelinteractor.app.scout

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import uk.pixelinteractor.app.speech.SpeechErrors

class ScoutListenSession(
    context: Context,
    private val machine: ScoutListenMachine = ScoutListenMachine(),
    private val onSend: (String) -> Unit,
    private val onSpeak: (String) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onHaptic: () -> Unit,
    private val lastSpoken: () -> String,
    private val commandOrTrigger: (String) -> Boolean,
    private val onPartial: (String) -> Unit = {}
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var recognizer: SpeechRecognizer? = null
    private val book = ListenSessionBook()
    private var listening: Boolean
        get() = book.listening
        set(value) { if (!value) book.markStopped() }
    private var restartScheduled = false
    private var lastStartAt = 0L
    private var talkBackPlaying = false
    private var speechBeganDuringTalkBack = false
    private var userSpeaking = false
    private var headphones = false
    private var warned = false
    private val samples = mutableListOf<Pair<Float, Boolean>>()
    private val periods = mutableListOf<TalkBackCheck.Period>()
    private val speechLevels = mutableListOf<Float>()
    private var periodLevels = mutableListOf<Float>()
    private var periodOverlaps = 0
    private var periodBeginnings = 0
    private var overlapDetected = false
    private var beepQuietUntil = 0L
    private var useOnDevice = Build.VERSION.SDK_INT >= 31
    private var recreateCount = 0

    private val tick = object : Runnable {
        override fun run() {
            dispatch(machine.onTick(now()))
            recoverStaleListener()
            if (machine.shouldListen(now()) && !listening && !restartScheduled) startRecognizer()
            main.postDelayed(this, 200)
        }
    }

    private val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            val active = configs.orEmpty().any {
                it.audioAttributes.usage == AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY
            }
            onTalkBackChanged(active)
        }
    }

    fun start() {
        refreshHeadphones()
        if (Build.VERSION.SDK_INT >= 26) audio.registerAudioPlaybackCallback(playback, main)
        dispatch(machine.onForeground(now()))
        main.removeCallbacks(tick)
        main.post(tick)
    }

    fun pause() {
        dispatch(machine.onPause())
        destroy()
        main.removeCallbacks(tick)
        if (Build.VERSION.SDK_INT >= 26) audio.unregisterAudioPlaybackCallback(playback)
    }

    fun speaking(active: Boolean, readingDocument: Boolean = false) = dispatch(machine.onSpeaking(active, now(), readingDocument))
    fun pending(active: Boolean) = dispatch(machine.onPending(active, now()))
    fun machine(): ScoutListenMachine = machine
    fun setDictating(active: Boolean) = machine.setDictating(active)

    private fun dispatch(effects: List<ScoutListenMachine.Effect>) {
        for (effect in effects) {
            when (effect) {
                ScoutListenMachine.Effect.Start -> startRecognizer()
                ScoutListenMachine.Effect.Stop -> cancelRecognizer()
                ScoutListenMachine.Effect.Cancel -> cancelRecognizer()
                ScoutListenMachine.Effect.Recreate -> destroy()
                ScoutListenMachine.Effect.Haptic -> onHaptic()
                ScoutListenMachine.Effect.Beep -> {
                    beepQuietUntil = now() + 250
                    uk.pixelinteractor.app.speech.Chime.quoteReminder()
                }
                is ScoutListenMachine.Effect.Send -> deliver(effect.text)
                is ScoutListenMachine.Effect.Commit -> deliver(effect.text, dictationCommit = true)
                is ScoutListenMachine.Effect.Speak -> onSpeak(effect.text)
                is ScoutListenMachine.Effect.Status -> onStatus(effect.text)
                is ScoutListenMachine.Effect.Later -> {
                    if (restartScheduled) continue
                    restartScheduled = true
                    val gen = machine.generation
                    val wait = effect.delayMs.coerceAtLeast(700)
                    main.postDelayed({
                        restartScheduled = false
                        if (gen == machine.generation && machine.canStart(now()) && !listening) startRecognizer()
                    }, wait)
                }
            }
        }
    }

    private fun deliver(text: String, dictationCommit: Boolean = false) {
        val cleaned = LoopClean.clean(text)
        val command = machine.dictating || commandOrTrigger(cleaned) || LoopGate.accepts(cleaned, false, false) || cleaned.lowercase().contains("search google")
        val accepted = ListenFilter.accept(
            cleaned,
            interruptListen = machine.interruptListen,
            lastSpoken = lastSpoken(),
            command = command,
            overlappedTalkBack = speechBeganDuringTalkBack,
            dictationCommit = dictationCommit
        )
        if (!dictationCommit) machine.markTurnDone()
        speechBeganDuringTalkBack = false
        if (accepted == null) {
            onStatus("Ignored")
            return
        }
        onSend(accepted)
    }

    private fun recoverStaleListener() {
        if (!book.resetIfStale(machine.generation)) return
        try {
            recognizer?.cancel()
        } catch (_: Exception) {
        }
        if (machine.shouldListen(now()) && !restartScheduled) startRecognizer()
    }

    private fun startRecognizer() {
        recoverStaleListener()
        if (listening || restartScheduled || !machine.canStart(now())) return
        if (now() - lastStartAt < 700) {
            if (!restartScheduled) {
                restartScheduled = true
                main.postDelayed({
                    restartScheduled = false
                    if (machine.canStart(now()) && !listening) startRecognizer()
                }, 700)
            }
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(app)) return
        ensureRecognizer()
        samples.clear()
        speechBeganDuringTalkBack = false
        userSpeaking = false
        val intent = speechIntent()
        try {
            recognizer?.startListening(intent)
            book.markStarted(machine.generation)
            lastStartAt = now()
        } catch (_: Exception) {
            destroy()
            dispatch(machine.onError(true, "Speech recognition had a client error.", now(), machine.generation))
        }
    }

    private fun ensureRecognizer() {
        if (recognizer != null) {
            recognizer?.setRecognitionListener(SessionListener(machine.generation))
            return
        }
        recognizer = createRecognizer().also {
            it.setRecognitionListener(SessionListener(machine.generation))
        }
    }

    private fun createRecognizer(): SpeechRecognizer {
        if (useOnDevice && Build.VERSION.SDK_INT >= 31) {
            try {
                if (SpeechRecognizer.isOnDeviceRecognitionAvailable(app)) {
                    return SpeechRecognizer.createOnDeviceSpeechRecognizer(app)
                }
            } catch (_: Exception) {
                useOnDevice = false
            }
        }
        return SpeechRecognizer.createSpeechRecognizer(app)
    }

    private fun speechIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            if (Build.VERSION.SDK_INT >= 33) {
                putExtra(RecognizerIntent.EXTRA_HIDE_PARTIAL_TRAILING_PUNCTUATION, true)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_BIASING_STRINGS,
                    arrayListOf(
                        "quote", "unquote", "first quote", "second quote", "third quote",
                        "full stop", "end all", "scratch that", "cancel request",
                        "must include", "exclude", "pdf only", "make it exact",
                        "Mojeek", "OpenAlex", "open alex", "Brave", "Bing", "DuckDuckGo", "Watson",
                        "search", "curator", "news", "entertainment", "short", "lengthy",
                        "Grok", "ask Grok", "Gemini", "Claude", "ChatGPT", "Perplexity",
                        "pause reading", "carry on", "keep reading", "save this page",
                        "join next pages", "gather today's research", "share today's research"
                    )
                )
            }
        }
    }

    private fun cancelRecognizer() {
        book.markStopped()
        try {
            recognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun destroy() {
        book.markStopped()
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        recreateCount += 1
    }

    private fun onTalkBackChanged(active: Boolean) {
        if (talkBackPlaying && !active) closePeriod()
        if (!talkBackPlaying && active) {
            periodLevels = mutableListOf()
            periodOverlaps = 0
            periodBeginnings = 0
        }
        talkBackPlaying = active
        dispatch(machine.onTalkBack(active, now()))
    }

    private fun closePeriod() {
        if (periodLevels.isEmpty() && periodOverlaps == 0 && periodBeginnings == 0) return
        periods += TalkBackCheck.Period(TalkBackCheck.typical(periodLevels), periodOverlaps, periodBeginnings)
        while (periods.size > 8) periods.removeAt(0)
        maybeWarn()
    }

    private fun maybeWarn() {
        if (warned) return
        refreshHeadphones()
        val user = TalkBackCheck.typical(speechLevels)
        if (TalkBackCheck.shouldWarn(periods, user, headphones, overlapDetected)) {
            warned = true
            onSpeak(TalkBackCheck.WARNING)
        }
    }

    private fun refreshHeadphones() {
        headphones = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }

    private fun now() = System.currentTimeMillis()

    private inner class SessionListener(private val gen: Int) : RecognitionListener {
        private fun live() = book.isLive(gen, machine.generation)

        override fun onReadyForSpeech(params: Bundle?) {
            if (!live()) return
            dispatch(machine.onReady(now(), machine.generation))
        }

        override fun onBeginningOfSpeech() {
            if (!live() || now() < beepQuietUntil) return
            userSpeaking = true
            if (talkBackPlaying) {
                speechBeganDuringTalkBack = true
                periodBeginnings += 1
                overlapDetected = true
            }
            dispatch(machine.onBeginning(now(), machine.generation))
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!live() || now() < beepQuietUntil) return
            samples += rmsdB to talkBackPlaying
            if (talkBackPlaying) periodLevels += rmsdB
            if (userSpeaking && !talkBackPlaying) speechLevels += rmsdB
            dispatch(machine.onRms(rmsdB, now(), machine.generation))
        }

        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            if (!live()) return
            userSpeaking = false
            machine.onEndOfSpeech(now(), machine.generation)
        }

        override fun onError(error: Int) {
            if (!live()) return
            book.markStopped()
            if (useOnDevice && SpeechErrors.shouldFallbackFromOnDevice(error)) {
                useOnDevice = false
                destroy()
            }
            val silence = SpeechErrors.isSilence(error)
            val recoverable = error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                error == SpeechRecognizer.ERROR_TOO_MANY_REQUESTS
            dispatch(
                machine.onError(
                    hard = !silence,
                    reason = "Speech recognition hit a ${SpeechErrors.humanName(error)}.",
                    now = now(),
                    gen = machine.generation
                )
            )
            if (recoverable) {
                // Stay silent; the machine backs off and restarts.
            }
        }

        override fun onResults(results: Bundle?) {
            if (!live()) return
            book.markStopped()
            val options = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val heard = LoopClean.pickAlternative(options)
            dispatch(machine.onFinal(heard, now(), machine.generation))
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!live() || now() < beepQuietUntil) return
            val options = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val heard = LoopClean.pickAlternative(options)
            if (heard.isNotBlank()) onPartial(heard)
            dispatch(machine.onPartial(heard, now(), machine.generation))
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
