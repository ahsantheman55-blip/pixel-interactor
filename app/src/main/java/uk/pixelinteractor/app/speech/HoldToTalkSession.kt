package uk.pixelinteractor.app.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class HoldToTalkSession(
    context: Context,
    private val machine: HoldToTalkMachine = HoldToTalkMachine(),
    private val onEffect: (HoldToTalkMachine.Effect) -> Unit
) : RecognitionListener {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var restartRetried = false
    private val timeoutRunnable = Runnable {
        dispatch(machine.onTimeout())
        destroyRecognizer()
    }
    private val restartRunnable = Runnable {
        if (machine.phase == HoldToTalkMachine.Phase.HOLDING ||
            machine.phase == HoldToTalkMachine.Phase.TOGGLE_LISTENING
        ) {
            startRecognizer(isRestart = true)
        }
    }
    private val tickRunnable = object : Runnable {
        override fun run() {
            dispatch(machine.onTick(now()))
            if (machine.phase == HoldToTalkMachine.Phase.HOLDING ||
                machine.phase == HoldToTalkMachine.Phase.TOGGLE_LISTENING
            ) {
                main.postDelayed(this, 200)
            }
        }
    }

    fun press() = dispatch(machine.onPress(now()))
    fun release() = dispatch(machine.onRelease(now()))
    fun toggle() = dispatch(machine.onToggle(now()))
    fun pause() {
        stopTimers()
        dispatch(machine.onPause())
        destroyRecognizer()
    }

    fun destroy() {
        pause()
    }

    private fun dispatch(effects: List<HoldToTalkMachine.Effect>) {
        for (effect in effects) {
            when (effect) {
                HoldToTalkMachine.Effect.StartRecognizer -> {
                    startRecognizer()
                    startTicks()
                }
                HoldToTalkMachine.Effect.RestartSegment -> {
                    main.removeCallbacks(restartRunnable)
                    main.postDelayed(restartRunnable, 150)
                }
                HoldToTalkMachine.Effect.StopListening -> {
                    stopTicks()
                    try {
                        recognizer?.stopListening()
                    } catch (_: Exception) {
                    }
                    main.removeCallbacks(timeoutRunnable)
                    main.postDelayed(timeoutRunnable, machine.resultTimeoutMs)
                }
                HoldToTalkMachine.Effect.Cancel -> {
                    stopTimers()
                    main.removeCallbacks(restartRunnable)
                    try {
                        recognizer?.cancel()
                    } catch (_: Exception) {
                    }
                    destroyRecognizer()
                }
                is HoldToTalkMachine.Effect.Send, is HoldToTalkMachine.Effect.Speak -> {
                    stopTimers()
                    main.removeCallbacks(restartRunnable)
                    destroyRecognizer()
                    onEffect(effect)
                }
                else -> onEffect(effect)
            }
        }
    }

    private fun startRecognizer(isRestart: Boolean = false) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            dispatch(machine.onSegmentEnded(now(), error = -1, silence = false))
            onEffect(HoldToTalkMachine.Effect.Speak(SpeechListenPolicy.failureMessage("no-recognizer")))
            return
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).also {
                it.setRecognitionListener(this)
            }
        }
        if (!isRestart) restartRetried = false
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, HoldToTalkMachine.SILENCE_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, HoldToTalkMachine.SILENCE_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000)
        }
        try {
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            retryOrDeliver(SpeechRecognizer.ERROR_CLIENT)
        }
    }

    private fun retryOrDeliver(error: Int) {
        if (!restartRetried &&
            (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT)
        ) {
            restartRetried = true
            destroyRecognizer()
            startRecognizer(isRestart = true)
            return
        }
        dispatch(machine.onSegmentEnded(now(), error = error, silence = false))
    }

    private fun startTicks() {
        main.removeCallbacks(tickRunnable)
        main.postDelayed(tickRunnable, 200)
    }

    private fun stopTicks() {
        main.removeCallbacks(tickRunnable)
    }

    private fun stopTimers() {
        stopTicks()
        main.removeCallbacks(timeoutRunnable)
        main.removeCallbacks(restartRunnable)
    }

    private fun destroyRecognizer() {
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    private fun now(): Long = System.currentTimeMillis()

    override fun onReadyForSpeech(params: Bundle?) {
        dispatch(machine.onReady(now()))
    }

    override fun onBeginningOfSpeech() {
        machine.onBeginningOfSpeech(now())
    }

    override fun onRmsChanged(rmsdB: Float) {
        machine.onRms(now(), rmsdB)
    }
    override fun onBufferReceived(buffer: ByteArray?) {}

    override fun onEndOfSpeech() {
        machine.onEndOfSpeech(now())
    }

    override fun onError(error: Int) {
        val waiting = machine.phase == HoldToTalkMachine.Phase.WAITING_FINAL ||
            machine.phase == HoldToTalkMachine.Phase.TOGGLE_WAITING
        if (waiting && error == SpeechRecognizer.ERROR_CLIENT) {
            dispatch(machine.onSegmentEnded(now(), error = null, silence = true))
            return
        }
        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
            retryOrDeliver(error)
            return
        }
        val silence = SpeechErrors.isSilence(error)
        dispatch(machine.onSegmentEnded(now(), error = error, silence = silence))
    }

    override fun onResults(results: Bundle?) {
        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        dispatch(machine.onFinal(heard, now()))
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val heard = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        machine.onPartial(heard, now())
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}
}
