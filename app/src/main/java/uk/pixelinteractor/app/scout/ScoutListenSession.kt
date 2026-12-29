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
    private val commandOrTrigger: (String) -> Boolean
) : RecognitionListener {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var segmentedFailed = false
    private var talkBackPlaying = false
    private var overlapped = false
    private var headphones = false
    private var warned = false
    private val samples = mutableListOf<Pair<Float, Boolean>>()
    private val periods = mutableListOf<TalkBackCheck.Period>()
    private val speechLevels = mutableListOf<Float>()
    private var periodLevels = mutableListOf<Float>()
    private var periodOverlaps = 0
    private var periodBeginnings = 0
    private var overlapDetected = false

    private val tick = object : Runnable {
        override fun run() {
            dispatch(machine.onTick(now()))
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

    fun speaking(active: Boolean) = dispatch(machine.onSpeaking(active, now()))
    fun pending(active: Boolean) = dispatch(machine.onPending(active, now()))
    fun machine(): ScoutListenMachine = machine

    private fun dispatch(effects: List<ScoutListenMachine.Effect>) {
        for (effect in effects) {
            when (effect) {
                ScoutListenMachine.Effect.Start -> startRecognizer()
                ScoutListenMachine.Effect.Stop -> stopRecognizer()
                ScoutListenMachine.Effect.Recreate -> {
                    destroy()
                }
                ScoutListenMachine.Effect.Haptic -> onHaptic()
                is ScoutListenMachine.Effect.Send -> deliver(effect.text)
                is ScoutListenMachine.Effect.Speak -> onSpeak(effect.text)
                is ScoutListenMachine.Effect.Status -> onStatus(effect.text)
                is ScoutListenMachine.Effect.Later -> main.postDelayed({
                    if (machine.canStart(now()) && !listening) startRecognizer()
                }, effect.delayMs)
            }
        }
    }

    private fun deliver(text: String) {
        val accepted = machine.acceptHeard(
            text,
            overlappedTalkBack = overlapped,
            commandOrTrigger = commandOrTrigger(text)
        )
        overlapped = false
        machine.markTurnDone()
        if (accepted == null) {
            onStatus("Ignored")
            startRecognizer()
            return
        }
        if (ScoutListenMachine.matchesLastSpoken(accepted, lastSpoken())) {
            onStatus("Ignored")
            startRecognizer()
            return
        }
        if (samples.any { !it.second }) {
            speechLevels += TalkBackCheck.typical(samples.filter { !it.second }.map { it.first })
        }
        onSend(accepted)
    }

    private fun startRecognizer() {
        if (listening || !machine.canStart(now())) return
        if (!SpeechRecognizer.isRecognitionAvailable(app)) return
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(app).also { it.setRecognitionListener(this) }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            if (Build.VERSION.SDK_INT >= 33 && !segmentedFailed) {
                putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS)
            }
        }
        try {
            recognizer?.startListening(intent)
            listening = true
        } catch (_: Exception) {
            destroy()
            dispatch(machine.onError(true, "Speech recognition had a client error.", now(), machine.generation))
        }
    }

    private fun stopRecognizer() {
        listening = false
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    private fun destroy() {
        listening = false
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    private fun onTalkBackChanged(active: Boolean) {
        if (talkBackPlaying && !active) closePeriod()
        if (!talkBackPlaying && active) {
            periodLevels = mutableListOf()
            periodOverlaps = 0
            periodBeginnings = 0
        }
        talkBackPlaying = active
        if (active && listening) overlapped = true
        dispatch(machine.onTalkBack(active, now()))
    }

    private fun closePeriod() {
        if (periodLevels.isEmpty() && periodOverlaps == 0 && periodBeginnings == 0) return
        periods += TalkBackCheck.Period(TalkBackCheck.typical(periodLevels), periodOverlaps, periodBeginnings)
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

    override fun onReadyForSpeech(params: Bundle?) {
        dispatch(machine.onReady(now(), machine.generation))
    }

    override fun onBeginningOfSpeech() {
        if (talkBackPlaying) {
            periodBeginnings += 1
            overlapDetected = true
        }
        dispatch(machine.onBeginning(now(), machine.generation))
    }

    override fun onRmsChanged(rmsdB: Float) {
        samples += rmsdB to talkBackPlaying
        if (talkBackPlaying) periodLevels += rmsdB
        dispatch(machine.onRms(rmsdB, now(), machine.generation))
    }

    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}

    override fun onError(error: Int) {
        listening = false
        if (Build.VERSION.SDK_INT >= 33 && !segmentedFailed && error == SpeechRecognizer.ERROR_CLIENT) {
            segmentedFailed = true
            destroy()
            startRecognizer()
            return
        }
        val silence = SpeechErrors.isSilence(error)
        val hard = !silence
        val reason = "Speech recognition hit a ${SpeechErrors.humanName(error)}."
        dispatch(machine.onError(hard, reason, now(), machine.generation))
    }

    override fun onResults(results: Bundle?) {
        listening = false
        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        dispatch(machine.onFinal(heard, now(), machine.generation))
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val heard = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        dispatch(machine.onPartial(heard, now(), machine.generation))
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}

    fun noteDiscardedOverlap() {
        periodOverlaps += 1
        overlapDetected = true
    }
}
