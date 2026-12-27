package uk.pixelinteractor.app.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceListener(
    context: Context,
    private val onHeard: (String) -> Unit,
    private val onPartial: (String) -> Unit = {},
    private val onFailed: (Int) -> Unit = {},
    private val canListen: () -> Boolean = { true }
) : RecognitionListener {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    @Volatile var running: Boolean = false
        private set

    fun start() {
        main.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                onFailed(SpeechRecognizer.ERROR_CLIENT)
                return@post
            }
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).also {
                    it.setRecognitionListener(this)
                }
            }
            running = true
            listenNow()
        }
    }

    fun stop() {
        running = false
        main.post {
            recognizer?.cancel()
        }
    }

    fun destroy() {
        running = false
        main.post {
            recognizer?.destroy()
            recognizer = null
        }
    }

    private fun listenNow() {
        if (!running) return
        if (!canListen()) {
            restartLater(400)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }
        try {
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            restartLater(400)
        }
    }

    private fun restartLater(delay: Long) {
        if (!running) return
        main.postDelayed({ listenNow() }, delay)
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}

    override fun onError(error: Int) {
        onFailed(error)
        val delay = when (error) {
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 600L
            SpeechRecognizer.ERROR_CLIENT -> 500L
            else -> 250L
        }
        restartLater(delay)
    }

    override fun onResults(results: Bundle?) {
        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        if (heard.isNotBlank() && canListen()) onHeard(heard)
        restartLater(200)
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val heard = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        if (heard.isNotBlank()) onPartial(heard)
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}
}
