package uk.pixelinteractor.app.speech

import android.media.AudioManager
import android.media.ToneGenerator

object Chime {
    fun play() {
        beep(400)
    }

    fun ready() {
        beep(120)
    }

    fun quoteReminder() {
        beep(80, 40)
    }

    private fun beep(durationMs: Int, volume: Int = 80) {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, volume)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, durationMs)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try {
                    tone.release()
                } catch (_: Exception) {
                }
            }, 600)
        } catch (_: Exception) {
        }
    }
}
