package uk.pixelinteractor.app.reading

object HandsFreeReading {
    enum class Action { CONTINUE, SKIP_SOURCE, PAUSE, OPEN, ASK, NONE }

    fun actionFor(text: String): Action {
        val value = text.lowercase().trim()
        return when {
            value == "stop" || value == "pause" || value == "stop reading" || value == "pause reading" -> Action.PAUSE
            value == "next" || value == "keep reading" || value == "continue reading" || value == "next one" -> Action.CONTINUE
            value == "next source" || value == "skip this source" -> Action.SKIP_SOURCE
            value.contains("open it") || value.contains("play it") || value.contains("open in the browser") || value.contains("open this") -> Action.OPEN
            value.startsWith("what ") || value.startsWith("who ") || value.startsWith("why ") || value.startsWith("how ") || value.contains("?") -> Action.ASK
            else -> Action.NONE
        }
    }

    fun wantsRead(text: String): Boolean {
        val value = text.lowercase()
        return value == "yes" || value == "read it" || value == "read the first one" ||
            value == "start reading" || value.contains("read the first")
    }

    fun wantsScreenRead(text: String): Boolean {
        val value = text.lowercase()
        return value.contains("read this page") || value.contains("read what's on screen") ||
            value.contains("read whats on screen") || value.contains("read what is on screen")
    }
}
