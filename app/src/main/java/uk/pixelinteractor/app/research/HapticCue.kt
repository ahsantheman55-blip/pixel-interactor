package uk.pixelinteractor.app.research

class HapticCue(
    val pauseMs: Long = 2000,
    val extraMs: Long = 3000
) {
    var enabled: Boolean = true
    var pauseAt: Long = 0
        private set
    var pulsed: Boolean = false
        private set

    fun speech(now: Long): Boolean {
        val cancelled = pulsed
        pauseAt = now
        pulsed = false
        return cancelled
    }

    fun shake(now: Long): Boolean {
        if (!enabled || pauseAt == 0L) return false
        pauseAt = now
        pulsed = false
        return true
    }

    fun tick(now: Long, dictating: Boolean): String? {
        if (!dictating || pauseAt == 0L) return null
        val quiet = now - pauseAt
        if (enabled && !pulsed && quiet >= pauseMs) {
            pulsed = true
            return "pulse"
        }
        if (enabled && pulsed && quiet >= pauseMs + extraMs) {
            pauseAt = 0
            pulsed = false
            return "send"
        }
        if (!enabled && quiet >= pauseMs + extraMs) {
            pauseAt = 0
            pulsed = false
            return "send"
        }
        return null
    }
}
