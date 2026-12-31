package uk.pixelinteractor.app.haptic

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class Haptics(context: Context) {
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        val manager = context.getSystemService(VibratorManager::class.java)
        manager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    fun fieldFilled() = pulse(40, 80)
    fun listenStart() = pulse(25, 60)
    fun listenStop() = pulse(25, 60)
    fun holdReady() = pulse(35, 140)
    fun holdRelease() = waveform(longArrayOf(0, 20, 40, 55))
    fun successBig() = waveform(longArrayOf(0, 80, 50, 180, 50, 220))
    fun error() = waveform(longArrayOf(0, 180, 70, 180))
    fun mark() = pulse(50, 120)
    fun pausePulse() = pulse(30, 90)
    fun stillListening() = waveform(longArrayOf(0, 18, 40, 18))
    fun questionSent() = pulse(80, 180)
    fun answerReady() = waveform(longArrayOf(0, 50, 60, 50))
    fun backInWatson() = pulse(120, 40)

    fun unsure() = pulse(12, 40)

    fun progress() = pulse(18, 50)

    fun control(kind: String, confident: Boolean = true) {
        if (!confident) {
            pulse(12, 40)
            return
        }
        when (kind) {
            "button" -> pulse(40, 180)
            "link" -> waveform(longArrayOf(0, 18, 30, 18))
            "text box", "field" -> pulse(22, 90)
            "slider" -> waveform(longArrayOf(0, 12, 20, 12, 20, 12))
            "heading" -> pulse(55, 140)
            else -> pulse(16, 70)
        }
    }

    private fun pulse(ms: Long, amplitude: Int) {
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createOneShot(ms, amplitude.coerceIn(1, 255)))
    }

    private fun waveform(timings: LongArray) {
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
    }
}
