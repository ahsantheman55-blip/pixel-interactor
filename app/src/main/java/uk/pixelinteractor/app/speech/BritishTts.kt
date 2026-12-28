package uk.pixelinteractor.app.speech

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale
import java.util.UUID

class BritishTts(
    context: Context,
    private val onIdle: () -> Unit,
    private val onSpeakStart: () -> Unit = {}
) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("watson_speech", Context.MODE_PRIVATE)
    private val tts = TextToSpeech(appContext, this)
    @Volatile var ready: Boolean = false
        private set
    @Volatile var speaking: Boolean = false
        private set
    var lastSpoken: String = ""
        private set
    private var pending: String? = null
    private var queued: Int = 0

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val uk = Locale.UK
        val result = tts.setLanguage(uk)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.language = Locale.UK
        }
        tts.setSpeechRate(prefs.getFloat("rate", 1.0f))
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        restoreVoice()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                speaking = true
                onSpeakStart()
            }

            override fun onDone(utteranceId: String?) {
                queued = (queued - 1).coerceAtLeast(0)
                if (queued == 0) {
                    speaking = false
                    onIdle()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                queued = (queued - 1).coerceAtLeast(0)
                if (queued == 0) {
                    speaking = false
                    onIdle()
                }
            }
        })
        ready = true
        pending?.let {
            pending = null
            speak(it)
        }
    }

    fun speak(text: String, flush: Boolean = true) {
        lastSpoken = if (flush || lastSpoken.isBlank()) text else "$lastSpoken $text"
        if (!ready) {
            pending = text
            return
        }
        if (flush) queued = 1 else queued += 1
        speaking = true
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts.speak(text, mode, null, UUID.randomUUID().toString())
    }

    fun speakChunks(chunks: List<String>, interrupt: Boolean = true) {
        if (chunks.isEmpty()) return
        chunks.forEachIndexed { index, chunk ->
            speak(chunk, flush = interrupt && index == 0)
        }
    }

    fun stop() {
        tts.stop()
        queued = 0
        speaking = false
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }

    fun currentVoiceName(): String {
        return tts.voice?.name ?: prefs.getString("voice", "default British voice") ?: "default British voice"
    }

    fun listVoices(): String {
        val voices = britishVoices()
        if (voices.isEmpty()) return "I can see no extra British voices. Android is using the default speech engine."
        return voices.take(8).mapIndexed { index, voice -> "${index + 1}. ${voice.name}" }.joinToString(". ")
    }

    fun nextVoice(): String {
        val voices = britishVoices()
        if (voices.isEmpty()) return "No other British voice is installed. You can add voices in Android text-to-speech settings."
        val current = tts.voice?.name
        val index = voices.indexOfFirst { it.name == current }
        val next = voices[(index + 1).mod(voices.size)]
        return useVoice(next)
    }

    fun chooseVoice(query: String): String {
        val voices = britishVoices().ifEmpty { tts.voices?.toList().orEmpty() }
        val match = voices.firstOrNull { it.name.contains(query, ignoreCase = true) }
            ?: return "I cannot find a voice called $query. Say list voices."
        return useVoice(match)
    }

    fun setRate(faster: Boolean): String {
        val rate = (prefs.getFloat("rate", 1.0f) + if (faster) 0.15f else -0.15f).coerceIn(0.6f, 1.6f)
        prefs.edit().putFloat("rate", rate).apply()
        tts.setSpeechRate(rate)
        return "Watson speech rate is now ${"%.2f".format(rate)}."
    }

    private fun useVoice(voice: Voice): String {
        val result = tts.setVoice(voice)
        return if (result == TextToSpeech.SUCCESS) {
            prefs.edit().putString("voice", voice.name).apply()
            "Watson voice is now ${voice.name}. TalkBack keeps its own voice."
        } else {
            "Android refused that voice."
        }
    }

    private fun restoreVoice() {
        val saved = prefs.getString("voice", null) ?: return
        val match = tts.voices?.firstOrNull { it.name == saved } ?: return
        tts.setVoice(match)
    }

    private fun britishVoices(): List<Voice> {
        val all = tts.voices?.toList().orEmpty()
        val uk = all.filter { voice ->
            val locale = voice.locale
            locale.language == "en" && (locale.country.equals("GB", true) || locale.country.equals("UK", true) || voice.name.contains("en-gb", true))
        }
        return uk.ifEmpty { all.filter { it.locale.language == "en" } }
    }
}
