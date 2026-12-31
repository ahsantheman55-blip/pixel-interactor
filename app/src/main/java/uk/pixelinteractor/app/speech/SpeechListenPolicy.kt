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
            "no-recognizer" -> "No speech recognizer is installed. Hold to talk after installing Google voice input."
            "permission" -> "Microphone permission is denied. Allow the microphone, then hold to talk."
            "no-match" -> "I did not catch any words. Hold to talk and try again."
            "network" -> "Speech recognition failed because the network is unavailable. Hold to talk and try again."
            "audio" -> "Speech recognition failed because of an audio error. Hold to talk and try again."
            "server" -> "Speech recognition failed because the speech server returned an error. Hold to talk and try again."
            "cancelled" -> "Listening was cancelled. Hold to talk when you want to speak."
            "busy" -> "Speech recognition is busy. Hold to talk and try again."
            else -> "Speech recognition failed: $reason. Hold to talk and try again."
        }
    }

    fun recognizerError(code: Int): String {
        val cause = SpeechErrors.humanName(code)
        return "Speech recognition failed because of a $cause. Hold to talk and try again."
    }
}
