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
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var restartScheduled = false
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
    private var sessionGeneration = 0
    private var beepQuietUntil = 0L

    private val tick = object : Runnable {
        override fun run() {
            dispatch(machine.onTick(now()))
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

    fun speaking(active: Boolean) = dispatch(machine.onSpeaking(active, now()))
    fun pending(active: Boolean) = dispatch(machine.onPending(active, now()))
    fun machine(): ScoutListenMachine = machine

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
                is ScoutListenMachine.Effect.Speak -> onSpeak(effect.text)
                is ScoutListenMachine.Effect.Status -> onStatus(effect.text)
                is ScoutListenMachine.Effect.Later -> {
                    restartScheduled = true
                    val gen = machine.generation
                    main.postDelayed({
                        restartScheduled = false
                        if (gen == machine.generation && machine.canStart(now()) && !listening) startRecognizer()
                    }, effect.delayMs)
                }
            }
        }
    }

    private fun deliver(text: String) {
        val command = commandOrTrigger(text) || text.lowercase().contains("search google")
        val accepted = machine.acceptHeard(text, speechBeganDuringTalkBack, command)
        machine.markTurnDone()
        speechBeganDuringTalkBack = false
        if (accepted == null) {
            onStatus("Ignored")
            return
        }
        if (!command && ScoutListenMachine.matchesLastSpoken(accepted, lastSpoken())) {
            onStatus("Ignored")
            return
        }
        if (speechLevels.isNotEmpty()) {
            // levels already recorded while the user was speaking
        }
        onSend(accepted)
    }

    private fun startRecognizer() {
        if (listening || restartScheduled || !machine.canStart(now())) return
        if (!SpeechRecognizer.isRecognitionAvailable(app)) return
        destroy()
        sessionGeneration = machine.generation
        samples.clear()
        speechBeganDuringTalkBack = false
        userSpeaking = false
        val gen = sessionGeneration
        recognizer = SpeechRecognizer.createSpeechRecognizer(app).also {
            it.setRecognitionListener(SessionListener(gen))
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
        }
        try {
            recognizer?.startListening(intent)
            listening = true
        } catch (_: Exception) {
            destroy()
            dispatch(machine.onError(true, "Speech recognition had a client error.", now(), machine.generation))
        }
    }

    private fun cancelRecognizer() {
        listening = false
        try {
            recognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun destroy() {
        listening = false
        try {
            recognizer?.cancel()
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
        private fun live() = gen == sessionGeneration && gen == machine.generation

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
            listening = false
            val silence = SpeechErrors.isSilence(error)
            dispatch(machine.onError(!silence, "Speech recognition hit a ${SpeechErrors.humanName(error)}.", now(), machine.generation))
        }

        override fun onResults(results: Bundle?) {
            if (!live()) return
            listening = false
            val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            dispatch(machine.onFinal(heard, now(), machine.generation))
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!live() || now() < beepQuietUntil) return
            val heard = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            dispatch(machine.onPartial(heard, now(), machine.generation))
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
