package uk.pixelinteractor.app.scout

class ScoutListenMachine(
    val silenceMs: Long = 3000,
    val quoteWaitMs: Long = 500,
    val resumeMs: Long = 600,
    val talkBackQuietMs: Long = 600,
    val watchdogMs: Long = 40000,
    val healthMs: Long = 20000
) {
    enum class Phase { OFF, LISTENING, QUOTE_WAIT, SLEEP, BACKOFF }

    sealed class Effect {
        data object Start : Effect()
        data object Stop : Effect()
        data object Recreate : Effect()
        data object Haptic : Effect()
        data class Send(val text: String) : Effect()
        data class Speak(val text: String) : Effect()
        data class Status(val text: String) : Effect()
        data class Later(val delayMs: Long) : Effect()
    }

    var phase: Phase = Phase.OFF
        private set
    var generation: Int = 0
        private set
    var sleeping: Boolean = false
        private set
    private var speaking = false
    private var pending = false
    private var pendingSince = 0L
    private var talkBack = false
    private var talkBackQuietAt = 0L
    private var speechEndedAt = 0L
    private var lastCallbackAt = 0L
    private var lastSpeechAt = 0L
    private var speechStarted = false
    private var heard = ""
    private var quoteWaitAt = 0L
    private var hapticArmed = true
    private var hardErrors = 0
    private var lastErrorSpeechAt = Long.MIN_VALUE / 4
    private var startedAt = 0L
    private var startupSampleUsed = false

    fun onForeground(now: Long): List<Effect> {
        if (startedAt == 0L) startedAt = now
        if (phase == Phase.OFF || phase == Phase.BACKOFF) {
            phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
            generation += 1
            lastCallbackAt = now
            return listOf(Effect.Start)
        }
        return emptyList()
    }

    fun onPause(): List<Effect> {
        phase = Phase.OFF
        generation += 1
        return listOf(Effect.Stop)
    }

    fun onSpeaking(active: Boolean, now: Long): List<Effect> {
        speaking = active
        if (active) {
            generation += 1
            return listOf(Effect.Stop)
        }
        speechEndedAt = now
        return listOf(Effect.Later(resumeMs))
    }

    fun onPending(active: Boolean, now: Long): List<Effect> {
        pending = active
        if (active) {
            pendingSince = now
            generation += 1
            return listOf(Effect.Stop)
        }
        return listOf(Effect.Later(resumeMs))
    }

    fun onTalkBack(active: Boolean, now: Long): List<Effect> {
        talkBack = active
        if (!active) talkBackQuietAt = now
        if (active && phase == Phase.LISTENING) {
            // Keep the open session so the self-check can sample TalkBack leakage.
            return emptyList()
        }
        return emptyList()
    }

    fun allowStartupSample(now: Long): Boolean {
        if (startupSampleUsed || startedAt == 0L) return false
        if (now - startedAt > 60000) return false
        startupSampleUsed = true
        return talkBack
    }

    fun canStart(now: Long): Boolean {
        if (speaking || pending) return false
        if (speechEndedAt > 0 && now - speechEndedAt < resumeMs) return false
        if (talkBack && now - talkBackQuietAt < talkBackQuietMs && !allowStartupSample(now)) return false
        if (talkBack && !startupSampleUsed && now - startedAt <= 60000) return true
        if (talkBack) return false
        return phase != Phase.OFF
    }

    fun onReady(now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (sleeping || !hapticArmed) return emptyList()
        hapticArmed = false
        return listOf(Effect.Haptic)
    }

    fun onPartial(text: String, now: Long, gen: Int): List<Effect> {
        if (gen != generation || text.isBlank()) return emptyList()
        lastCallbackAt = now
        heard = text.trim()
        noteSpeech(now)
        if (phase == Phase.QUOTE_WAIT) {
            phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
            quoteWaitAt = 0
        }
        return emptyList()
    }

    fun onRms(level: Float, now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (speechStarted && level >= 1.5f) lastSpeechAt = now
        if (phase == Phase.QUOTE_WAIT && level >= 1.5f) {
            phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
            quoteWaitAt = 0
            noteSpeech(now)
        }
        return emptyList()
    }

    fun onBeginning(now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        noteSpeech(now)
        if (phase == Phase.QUOTE_WAIT) {
            phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
            quoteWaitAt = 0
        }
        return emptyList()
    }

    fun onFinal(text: String, now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (text.isNotBlank()) heard = join(heard, text)
        return finishOrHold(now)
    }

    fun onSilenceEnd(now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (heard.isBlank()) {
            return reconnect(now, 250)
        }
        return finishOrHold(now)
    }

    fun onError(hard: Boolean, reason: String, now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (!hard) return reconnect(now, 250)
        hardErrors += 1
        val delay = when (hardErrors) {
            1 -> 1000L
            2 -> 2000L
            3 -> 5000L
            else -> 10000L
        }
        phase = Phase.BACKOFF
        generation += 1
        val effects = mutableListOf<Effect>(Effect.Recreate, Effect.Later(delay))
        if (!sleeping && now - lastErrorSpeechAt >= 60000) {
            lastErrorSpeechAt = now
            effects += Effect.Speak(reason)
        }
        return effects
    }

    fun onTick(now: Long): List<Effect> {
        if (pending && now - pendingSince >= watchdogMs) {
            pending = false
        }
        if (phase == Phase.QUOTE_WAIT && now - quoteWaitAt >= quoteWaitMs) {
            return deliver(now)
        }
        if ((phase == Phase.LISTENING || phase == Phase.SLEEP) && speechStarted && now - lastSpeechAt >= silenceMs) {
            return finishOrHold(now)
        }
        if (phase != Phase.OFF && lastCallbackAt > 0 && now - lastCallbackAt >= healthMs) {
            generation += 1
            lastCallbackAt = now
            return listOf(Effect.Recreate, Effect.Start)
        }
        if (phase == Phase.BACKOFF && canStart(now)) {
            phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
            generation += 1
            return listOf(Effect.Start)
        }
        if ((phase == Phase.OFF || speaking || pending) && !speaking && !pending && canStart(now) && phase != Phase.LISTENING && phase != Phase.SLEEP && phase != Phase.QUOTE_WAIT) {
            phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
            generation += 1
            return listOf(Effect.Start)
        }
        if (!speaking && !pending && (phase == Phase.LISTENING || phase == Phase.SLEEP) && canStart(now)) {
            return emptyList()
        }
        if (!speaking && !pending && speechEndedAt > 0 && now - speechEndedAt >= resumeMs && phase != Phase.LISTENING && phase != Phase.SLEEP && phase != Phase.QUOTE_WAIT && phase != Phase.OFF) {
            phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
            generation += 1
            hapticArmed = !sleeping
            return listOf(Effect.Start)
        }
        return emptyList()
    }

    fun acceptHeard(text: String, overlappedTalkBack: Boolean, commandOrTrigger: Boolean): String? {
        val cleaned = text.trim()
        if (cleaned.isBlank()) return null
        if (overlappedTalkBack && !commandOrTrigger) return null
        if (isTalkBackPhrase(cleaned) || isUiLabel(cleaned)) return null
        return cleaned
    }

    fun sleep(now: Long): List<Effect> {
        sleeping = true
        phase = Phase.SLEEP
        hapticArmed = false
        return listOf(Effect.Speak("Going to sleep. Say wake up Dr Watson when you want me."))
    }

    fun wake(): List<Effect> {
        sleeping = false
        phase = Phase.LISTENING
        hapticArmed = true
        return listOf(Effect.Speak("I'm awake."))
    }

    fun greetingOnly(): List<Effect> {
        hapticArmed = true
        return listOf(Effect.Speak("Hello. Go ahead."))
    }

    fun markTurnDone() {
        hapticArmed = !sleeping
        heard = ""
        speechStarted = false
    }

    private fun finishOrHold(now: Long): List<Effect> {
        if (ScoutGate.endsWithCloser(heard) && phase != Phase.QUOTE_WAIT) {
            phase = Phase.QUOTE_WAIT
            quoteWaitAt = now
            return listOf(Effect.Later(quoteWaitMs))
        }
        return deliver(now)
    }

    private fun deliver(now: Long): List<Effect> {
        val text = heard
        heard = ""
        speechStarted = false
        phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
        generation += 1
        return if (text.isBlank()) reconnect(now, 250) else listOf(Effect.Stop, Effect.Send(text))
    }

    private fun reconnect(now: Long, delay: Long): List<Effect> {
        generation += 1
        lastCallbackAt = now
        return listOf(Effect.Stop, Effect.Later(delay), Effect.Start)
    }

    private fun noteSpeech(now: Long) {
        speechStarted = true
        lastSpeechAt = now
    }

    private fun join(left: String, right: String): String {
        if (left.isBlank()) return right.trim()
        if (right.isBlank() || left.endsWith(right.trim())) return left
        return "$left ${right.trim()}".replace(Regex("\\s+"), " ").trim()
    }

    companion object {
        fun isTalkBackPhrase(text: String): Boolean {
            val lower = text.lowercase()
            return lower.contains("talkback") || lower.contains("double tap to activate") ||
                lower == "screen reader" || lower.startsWith("showing ")
        }

        fun isUiLabel(text: String): Boolean {
            val lower = text.lowercase().trim()
            return lower in setOf(
                "watson", "run", "run typed command", "typed command", "type a command",
                "watson page", "use google voice sheet", "talk to watson"
            )
        }

        fun greeting(raw: String): Pair<Boolean, String> {
            val text = raw.trim()
            val lower = text.lowercase().replace("dr.", "dr").replace("doctor", "dr")
            val prefixes = listOf("hello dr watson", "hello watson", "hi watson", "hi dr watson")
            val hit = prefixes.firstOrNull { lower == it || lower.startsWith("$it ") } ?: return false to text
            val rest = text.substring(hit.length).trim().trimStart(',', '.', ' ')
            return true to rest
        }

        fun sleepPhrase(raw: String): Boolean {
            val lower = raw.lowercase().replace("dr.", "dr").replace(Regex("[^a-z ]"), " ").replace(Regex("\\s+"), " ").trim()
            return lower in setOf("go to sleep", "go to sleep dr watson", "sleep now", "go to sleep doctor watson")
        }

        fun wakePhrase(raw: String): Pair<Boolean, String> {
            val text = raw.trim()
            val lower = text.lowercase().replace("dr.", "dr").replace("doctor", "dr")
            val prefixes = listOf("wake up dr watson", "wake up watson", "wake up")
            val hit = prefixes.firstOrNull { lower == it || lower.startsWith("$it ") } ?: return false to text
            val rest = text.drop(hit.length).trim().trimStart(',', '.', ' ')
            return true to rest
        }

        fun matchesLastSpoken(heard: String, spoken: String): Boolean {
            if (spoken.isBlank() || heard.isBlank()) return false
            val a = heard.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
            val b = spoken.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
            return a == b || (a.length > 12 && b.contains(a))
        }
    }
}
