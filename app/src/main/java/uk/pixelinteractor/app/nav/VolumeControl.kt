package uk.pixelinteractor.app.nav

import android.content.Context
import android.media.AudioManager

object VolumeControl {
    fun apply(context: Context, argument: String): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            when (argument) {
                "watson up" -> change(audio, AudioManager.STREAM_MUSIC, 1, "Watson")
                "watson down" -> change(audio, AudioManager.STREAM_MUSIC, -1, "Watson")
                "talkback up" -> change(audio, AudioManager.STREAM_ACCESSIBILITY, 1, "TalkBack")
                "talkback down" -> change(audio, AudioManager.STREAM_ACCESSIBILITY, -1, "TalkBack")
                else -> report(audio)
            }
        } catch (_: Exception) {
            "Android refused a volume change. Watson speech uses the media stream, and TalkBack uses the accessibility stream, where the phone allows separate volumes."
        }
    }

    private fun report(audio: AudioManager): String {
        val watson = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val watsonMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val talk = try {
            audio.getStreamVolume(AudioManager.STREAM_ACCESSIBILITY)
        } catch (_: Exception) {
            -1
        }
        val talkMax = try {
            audio.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)
        } catch (_: Exception) {
            -1
        }
        val talkText = if (talk < 0) "I cannot read TalkBack volume on this phone."
        else "TalkBack accessibility volume is $talk of $talkMax."
        return "Watson media volume is $watson of $watsonMax. $talkText The two streams can be separate. Both can still be heard at once."
    }

    private fun change(audio: AudioManager, stream: Int, delta: Int, label: String): String {
        val max = audio.getStreamMaxVolume(stream)
        val next = (audio.getStreamVolume(stream) + delta).coerceIn(0, max)
        audio.setStreamVolume(stream, next, 0)
        return "$label volume is now $next of $max."
    }
}
