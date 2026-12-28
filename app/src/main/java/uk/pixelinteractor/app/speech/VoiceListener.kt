package uk.pixelinteractor.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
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
    private val onRecovered: () -> Unit = {},
    private val canListen: () -> Boolean = { true }
) : RecognitionListener {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var usingOnDevice = false
    private val retryRunnable = Runnable { listenNow() }
    @Volatile var running: Boolean = false
        private set

    fun start() {
        main.post {
            running = true
            if (listening) return@post
            listenNow()
        }
    }

    fun forceListen() {
        main.post {
            running = true
            listening = false
            main.removeCallbacks(retryRunnable)
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
            }
            recreateRecognizer()
            listenNow()
        }
    }

    fun stop() {
        running = false
        listening = false
        main.removeCallbacks(retryRunnable)
        main.post {
            recognizer?.cancel()
        }
    }

    fun destroy() {
        running = false
        listening = false
        main.removeCallbacks(retryRunnable)
        main.post {
            recognizer?.destroy()
            recognizer = null
        }
    }

    private fun listenNow() {
        if (!running) return
        main.removeCallbacks(retryRunnable)
        if (listening) return
        if (!canListen()) {
            restartLater(400)
            return
        }
        if (!ensureRecognizer()) {
            onFailed(-1)
            restartLater(3000)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            if (usingOnDevice) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        try {
            listening = true
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            listening = false
            recreateRecognizer()
            restartLater(800)
        }
    }

    private fun ensureRecognizer(): Boolean {
        if (recognizer != null) return true
        val onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        val cloud = SpeechRecognizer.isRecognitionAvailable(appContext)
        if (!onDevice && !cloud) return false
        recognizer = if (onDevice && !forceCloud) {
            usingOnDevice = true
            SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
        } else {
            usingOnDevice = false
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }.also { it.setRecognitionListener(this) }
        return true
    }

    private var forceCloud = false

    private fun recreateRecognizer() {
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        listening = false
    }

    private fun restartLater(delay: Long) {
        if (!running) return
        main.removeCallbacks(retryRunnable)
        main.postDelayed(retryRunnable, delay)
    }

    override fun onReadyForSpeech(params: Bundle?) {
        onRecovered()
    }
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}

    override fun onError(error: Int) {
        listening = false
        if (SpeechErrors.shouldPromptRetry(error)) {
            recreateRecognizer()
            onFailed(error)
            return
        }
        if (SpeechErrors.isSilence(error)) {
            restartLater(300)
            return
        }
        if (usingOnDevice && SpeechErrors.shouldFallbackFromOnDevice(error)) {
            forceCloud = true
            recreateRecognizer()
            onFailed(error)
            restartLater(800)
            return
        }
        onFailed(error)
        if (SpeechErrors.needsRecreate(error)) {
            recreateRecognizer()
            restartLater(1200)
        } else {
            restartLater(400)
        }
    }

    override fun onResults(results: Bundle?) {
        listening = false
        onRecovered()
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
