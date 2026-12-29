package uk.pixelinteractor.app.scout

class ScoutListenMachine(
    val silenceMs: Long = 3000,
    val quoteWaitMs: Long = 500,
    val quoteBeepMs: Long = 3000,
    val quoteAfterBeepMs: Long = 2000,
    val resumeMs: Long = 2000,
    val talkBackQuietMs: Long = 600,
    val watchdogMs: Long = 40000,
    val healthMs: Long = 20000,
    val maxUtteranceMs: Long = 45000,
    val dictationRemindMs: Long = 45000
) {
    enum class Phase { OFF, LISTENING, QUOTE_WAIT, SLEEP, BACKOFF }

    sealed class Effect {
        data object Start : Effect()
        data object Stop : Effect()
        data object Cancel : Effect()
        data object Recreate : Effect()
        data object Haptic : Effect()
        data object Beep : Effect()
        data class Send(val text: String) : Effect()
        data class Commit(val text: String) : Effect()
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
    private var committed = ""
    private var partial = ""
    private var heard = ""
    private var quoteWaitAt = 0L
    private var quoteClosed = false
    private var quoteBeeped = false
    private var quoteBeepAt = 0L
    private var holdUntil = 0L
    private var utteranceStartedAt = 0L
    private var speechEnded = false
    private var ambient = 1.0f
    private var backoffUntil = 0L
    private var restartPending = false
    private var hapticArmed = true
    private var hardErrors = 0
    private var lastErrorSpeechAt = Long.MIN_VALUE / 4
    private var failureStartedAt = 0L
    private var startedAt = 0L
    private var startupSampleUsed = false
    private var mumbleSpoken = false
    private var openQuoteAt = 0L
    var dictating: Boolean = false
        private set
    private var dictationQuietAt = 0L
    private var dictationReminded = false

    fun setDictating(active: Boolean) {
        dictating = active
        if (!active) {
            dictationQuietAt = 0
            dictationReminded = false
        }
    }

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

    fun onSpeaking(active: Boolean, now: Long, readingDocument: Boolean = false): List<Effect> {
        speaking = active
        if (active) {
            val pendingText = joined()
            clearHeard()
            clearQuoteWait()
            generation += 1
            interruptListen = readingDocument
            val effects = mutableListOf<Effect>(Effect.Cancel)
            if (dictating && pendingText.isNotBlank()) effects += Effect.Commit(pendingText)
            if (readingDocument) effects += Effect.Start
            return effects
        }
        interruptListen = false
        clearHeard()
        speechEndedAt = now
        generation += 1
        hardErrors = 0
        failureStartedAt = 0
        backoffUntil = 0
        if (phase == Phase.BACKOFF) phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
        return listOf(Effect.Cancel, Effect.Later(resumeMs))
    }

    fun onPending(active: Boolean, now: Long): List<Effect> {
        pending = active
        if (active) {
            clearHeard()
            clearQuoteWait()
            pendingSince = now
            generation += 1
            return listOf(Effect.Cancel)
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

    var interruptListen: Boolean = false
        private set

    fun canStart(now: Long): Boolean {
        if (pending) return false
        if (speaking && !interruptListen) return false
        if (speechEndedAt > 0 && now - speechEndedAt < resumeMs) return false
        if (talkBack) return false
        if (talkBackQuietAt > 0 && now - talkBackQuietAt < talkBackQuietMs) return false
        if (phase == Phase.BACKOFF && now < backoffUntil) return false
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
        if (interruptListen) {
            return if (LoopPunct.isInterrupt(text)) listOf(Effect.Send(LoopClean.clean(text))) else emptyList()
        }
        partial = LoopClean.clean(text)
        heard = joined()
        noteSpeech(now)
        if (dictating) dictationReminded = false
        if (ScoutGate.hasQuoteMarker(heard) && !ScoutGate.hasClosedQuote(heard)) openQuoteAt = now
        if (ScoutGate.hasClosedQuote(heard)) {
            quoteClosed = true
            quoteBeeped = false
            quoteBeepAt = 0
            phase = Phase.QUOTE_WAIT
            quoteWaitAt = now
        } else if (phase == Phase.QUOTE_WAIT && !ScoutGate.hasClosedQuote(heard)) {
            clearQuoteWait()
        }
        return emptyList()
    }

    fun onRms(level: Float, now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (!speechStarted) ambient = (ambient * 0.8f) + (level * 0.2f)
        val loud = level >= ambient + 2.0f
        if (speechStarted && !speechEnded && loud) lastSpeechAt = now
        return emptyList()
    }

    fun onEndOfSpeech(now: Long, gen: Int) {
        if (gen != generation) return
        speechEnded = true
        lastCallbackAt = now
    }

    fun onBeginning(now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        noteSpeech(now)
        if (quoteClosed) {
            quoteBeeped = false
            quoteBeepAt = 0
        }
        return emptyList()
    }

    fun onFinal(text: String, now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (interruptListen) {
            clearHeard()
            return if (LoopPunct.isInterrupt(text)) listOf(Effect.Send(LoopClean.clean(text)), Effect.Start)
            else listOf(Effect.Start)
        }
        if (text.isNotBlank()) {
            partial = LoopClean.clean(text)
            commitPartial()
        }
        heard = joined()
        hardErrors = 0
        failureStartedAt = 0
        if (dictating) {
            if (LoopPunct.hasEndAll(heard) || LoopPunct.isCancel(heard) || LoopPunct.hasFullStop(heard) || LoopGate.isShortCommand(heard)) return deliver(now)
            dictationQuietAt = now
            return listOf(Effect.Later(700), Effect.Start)
        }
        if (LoopGate.isShortCommand(heard) || LoopGate.isCommandPhrase(heard)) return deliver(now)
        holdUntil = lastSpeechAt + silenceMs
        return listOf(Effect.Later(700), Effect.Start)
    }

    fun onSilenceEnd(now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (interruptListen) {
            clearHeard()
            return reconnect(now, 700)
        }
        if (partial.isNotBlank()) commitPartial()
        if (joined().isBlank()) {
            return reconnect(now, 700)
        }
        heard = joined()
        if (dictating) {
            if (LoopPunct.hasEndAll(heard) || LoopPunct.isCancel(heard) || LoopPunct.hasFullStop(heard)) return deliver(now)
            dictationQuietAt = now
            return listOf(Effect.Later(700), Effect.Start)
        }
        holdUntil = lastSpeechAt + silenceMs
        return listOf(Effect.Later(700), Effect.Start)
    }

    fun onError(hard: Boolean, reason: String, now: Long, gen: Int): List<Effect> {
        if (gen != generation) return emptyList()
        lastCallbackAt = now
        if (interruptListen) {
            clearHeard()
            return reconnect(now, 700)
        }
        if (!hard) {
            if (partial.isNotBlank()) commitPartial()
            return reconnect(now, 700)
        }
        hardErrors += 1
        if (failureStartedAt == 0L) failureStartedAt = now
        val delay = when (hardErrors) {
            1 -> 1000L
            2 -> 2000L
            3 -> 5000L
            else -> 10000L
        }
        phase = Phase.BACKOFF
        backoffUntil = now + delay
        generation += 1
        val effects = mutableListOf<Effect>(if (hardErrors >= 3) Effect.Recreate else Effect.Stop, Effect.Later(delay))
        if (!sleeping && now - failureStartedAt >= 30000 && now - lastErrorSpeechAt >= 30000) {
            lastErrorSpeechAt = now
            effects += Effect.Speak(reason)
        }
        return effects
    }

    fun onTick(now: Long): List<Effect> {
        if (pending && now - pendingSince >= watchdogMs) {
            pending = false
        }
        if (!dictating && quoteClosed && joined().isNotBlank()) {
            if (!quoteBeeped && now - lastSpeechAt >= quoteBeepMs) {
                quoteBeeped = true
                quoteBeepAt = now
                return listOf(Effect.Beep)
            }
            if (quoteBeeped && now - quoteBeepAt >= quoteAfterBeepMs) {
                return deliver(now)
            }
        }
        if (!dictating && openQuoteAt > 0 && !ScoutGate.hasClosedQuote(joined()) && now - openQuoteAt >= 8000 && now - lastSpeechAt >= silenceMs) {
            openQuoteAt = 0
            return deliver(now)
        }
        if (!dictating && utteranceStartedAt > 0 && now - utteranceStartedAt >= maxUtteranceMs && joined().isNotBlank()) {
            return deliver(now)
        }
        if (dictating && !speaking && !pending && dictationQuietAt > 0 && now - dictationQuietAt >= dictationRemindMs && !dictationReminded) {
            dictationReminded = true
            return listOf(Effect.Speak("Say end all to search, or scratch that to cancel."))
        }
        if (!dictating && holdUntil > 0 && now >= holdUntil && joined().isNotBlank()) {
            holdUntil = 0
            return finishOrHold(now)
        }
        if (!dictating && !quoteClosed && (phase == Phase.LISTENING || phase == Phase.SLEEP) && speechStarted && now - lastSpeechAt >= silenceMs) {
            return finishOrHold(now)
        }
        if (phase == Phase.LISTENING && !pending && lastCallbackAt > 0 && now - lastCallbackAt >= healthMs && hardErrors > 0) {
            generation += 1
            lastCallbackAt = now
            return listOf(Effect.Recreate, Effect.Start)
        }
        if (phase == Phase.BACKOFF && now >= backoffUntil && canStart(now)) {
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
        committed = ""
        partial = ""
        heard = ""
        speechStarted = false
        speechEnded = false
        holdUntil = 0
        utteranceStartedAt = 0
        quoteClosed = false
        quoteBeeped = false
        quoteBeepAt = 0
        quoteWaitAt = 0
        openQuoteAt = 0
        dictationQuietAt = 0
    }

    private fun clearHeard() {
        committed = ""
        partial = ""
        heard = ""
        speechStarted = false
        speechEnded = false
        holdUntil = 0
        utteranceStartedAt = 0
    }

    fun shouldListen(now: Long): Boolean =
        phase != Phase.OFF && canStart(now) && (phase == Phase.LISTENING || phase == Phase.SLEEP || phase == Phase.QUOTE_WAIT || phase == Phase.BACKOFF)

    private fun clearQuoteWait() {
        if (phase == Phase.QUOTE_WAIT) phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
        quoteWaitAt = 0
        quoteClosed = false
        quoteBeeped = false
        quoteBeepAt = 0
    }

    private fun commitPartial() {
        if (partial.isBlank()) return
        committed = if (committed.isBlank()) partial else "$committed $partial"
        partial = ""
    }

    private fun joined(): String {
        return listOf(committed, partial).filter { it.isNotBlank() }.joinToString(" ").replace(Regex("\\s+"), " ").trim()
    }

    private fun finishOrHold(now: Long): List<Effect> {
        if (ScoutGate.hasClosedQuote(heard) || (ScoutGate.hasQuoteMarker(heard) && !ScoutGate.hasClosedQuote(heard) && openQuoteAt > 0 && System.currentTimeMillis() - openQuoteAt < 8000)) {
            if (ScoutGate.hasClosedQuote(heard)) {
                quoteClosed = true
                phase = Phase.QUOTE_WAIT
                quoteWaitAt = now
            }
            return emptyList()
        }
        if (dictating) {
            if (LoopPunct.hasEndAll(heard) || LoopPunct.isCancel(heard) || LoopPunct.hasFullStop(heard)) return deliver(now)
            return emptyList()
        }
        if (speechStarted && LoopClean.isMumble(heard) && !sleeping) {
            val speak = if (!mumbleSpoken) listOf(Effect.Speak("I heard a mumble.")) else emptyList()
            mumbleSpoken = true
            clearHeard()
            return speak
        }
        mumbleSpoken = false
        return deliver(now)
    }

    private fun deliver(now: Long): List<Effect> {
        val text = heard
        heard = ""
        speechStarted = false
        phase = if (sleeping) Phase.SLEEP else Phase.LISTENING
        generation += 1
        quoteClosed = false
        quoteBeeped = false
        quoteBeepAt = 0
        return if (text.isBlank()) reconnect(now, 250) else listOf(Effect.Stop, Effect.Send(text))
    }

    private fun reconnect(now: Long, delay: Long): List<Effect> {
        generation += 1
        lastCallbackAt = now
        return listOf(Effect.Stop, Effect.Later(delay), Effect.Start)
    }

    private fun noteSpeech(now: Long) {
        if (!speechStarted) utteranceStartedAt = now
        speechStarted = true
        speechEnded = false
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

        fun words(raw: String): List<String> =
            raw.lowercase().replace("dr.", "dr").replace("doctor", "dr")
                .replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
                .split(" ").filter { it.isNotBlank() && it != "ok" && it != "hey" }

        fun greeting(raw: String): Pair<Boolean, String> {
            val tokens = words(raw)
            val joined = tokens.joinToString(" ")
            if (joined.contains("hello dr watson") || joined.contains("hello watson")) {
                val rest = joined.substringAfter("watson").trim()
                if (rest.startsWith("back")) return true to ""
                return true to rest
            }
            val prefixes = listOf(listOf("hello", "dr", "watson"), listOf("hello", "watson"), listOf("hi", "watson"), listOf("hi", "dr", "watson"))
            val hit = prefixes.firstOrNull { tokens.size >= it.size && tokens.take(it.size) == it } ?: return false to raw.trim()
            return true to tokens.drop(hit.size).joinToString(" ")
        }

        fun sleepPhrase(raw: String): Boolean {
            val lower = words(raw).joinToString(" ")
            return lower.contains("go to sleep") || lower == "sleep now" ||
                lower.contains("sleep dr watson") || lower.contains("au revoir")
        }

        fun wakePhrase(raw: String): Pair<Boolean, String> {
            val tokens = words(raw)
            val joined = tokens.joinToString(" ")
            if (joined.contains("wake up") && joined.contains("watson")) {
                return true to joined.substringAfter("watson").trim()
            }
            if (joined.contains("hello dr watson")) return true to ""
            val prefixes = listOf(listOf("wake", "up", "dr", "watson"), listOf("wake", "up", "watson"), listOf("wake", "up"))
            val hit = prefixes.firstOrNull { tokens.size >= it.size && tokens.take(it.size) == it } ?: return false to raw.trim()
            return true to tokens.drop(hit.size).joinToString(" ")
        }

        fun matchesLastSpoken(heard: String, spoken: String): Boolean {
            if (spoken.isBlank() || heard.isBlank()) return false
            val a = heard.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
            val b = spoken.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
            if (a == b) return true
            return a.length > 12 && b.contains(a) && a.length * 2 >= b.length
        }
    }
}
