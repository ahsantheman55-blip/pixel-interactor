package uk.pixelinteractor.app.speech

import android.media.AudioManager
import android.media.ToneGenerator

object Chime {
    fun play() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 400)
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
