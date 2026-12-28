package uk.pixelinteractor.app.speech

object SpeechListenPolicy {
    const val AUTO_LISTEN = false

    fun mayStartListening(userTappedListen: Boolean): Boolean {
        return userTappedListen && !AUTO_LISTEN || userTappedListen
    }

    fun autoStartPaths(): List<String> {
        return listOf(
            "tts-onIdle",
            "activity-onResume",
            "activity-onPause",
            "activity-applyAwake",
            "listen-service",
            "wake-up",
            "recognizer-retry",
            "accessibility-event"
        )
    }

    fun failureMessage(reason: String): String {
        return when (reason) {
            "no-recognizer" -> "No speech recognizer is installed. Tap Listen after installing Google voice input."
            "permission" -> "Microphone permission is denied. Allow the microphone, then tap Listen."
            "no-match" -> "I did not catch any words. Tap Listen and try again."
            "network" -> "Speech recognition failed because the network is unavailable. Tap Listen and try again."
            "audio" -> "Speech recognition failed because of an audio error. Tap Listen and try again."
            "server" -> "Speech recognition failed because the speech server returned an error. Tap Listen and try again."
            "cancelled" -> "Listening was cancelled. Tap Listen when you want to speak."
            "busy" -> "Speech recognition is busy. Tap Listen and try again."
            else -> "Speech recognition failed: $reason. Tap Listen and try again."
        }
    }
}
