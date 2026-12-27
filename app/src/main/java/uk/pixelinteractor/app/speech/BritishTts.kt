package uk.pixelinteractor.app.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

class BritishTts(context: Context, private val onIdle: () -> Unit) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    @Volatile var ready: Boolean = false
        private set
    @Volatile var speaking: Boolean = false
        private set
    var lastSpoken: String = ""
        private set
    private var pending: String? = null

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val uk = Locale.UK
        val result = tts.setLanguage(uk)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.language = Locale.UK
        }
        tts.setSpeechRate(1.0f)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                speaking = true
            }

            override fun onDone(utteranceId: String?) {
                speaking = false
                onIdle()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                speaking = false
                onIdle()
            }
        })
        ready = true
        pending?.let {
            pending = null
            speak(it)
        }
    }

    fun speak(text: String, flush: Boolean = true) {
        lastSpoken = text
        if (!ready) {
            pending = text
            return
        }
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts.speak(text, mode, null, UUID.randomUUID().toString())
    }

    fun stop() {
        tts.stop()
        speaking = false
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
