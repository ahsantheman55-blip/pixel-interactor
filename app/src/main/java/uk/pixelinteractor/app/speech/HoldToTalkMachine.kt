package uk.pixelinteractor.app.speech

/**
 * Pure hold-to-talk state machine. The Android recognizer drives this, and unit tests
 * exercise the same transitions without a device.
 */
class HoldToTalkMachine(
    private val minHoldMs: Long = 280,
    private val maxRestarts: Int = 6,
    val resultTimeoutMs: Long = 2000,
    val silenceMs: Long = SILENCE_MS,
    val startWaitMs: Long = 8000,
    val maxTurnMs: Long = 45000
) {
    enum class Phase { IDLE, HOLDING, WAITING_FINAL, TOGGLE_LISTENING, TOGGLE_WAITING }

    sealed class Effect {
        data object StartRecognizer : Effect()
        data object StopListening : Effect()
        data object RestartSegment : Effect()
        data object ReadyCue : Effect()
        data object ReleaseCue : Effect()
        data object Cancel : Effect()
        data class Send(val text: String) : Effect()
        data class Speak(val message: String) : Effect()
    }

    var phase: Phase = Phase.IDLE
        private set
    private var pressedAt: Long = 0
    private var turnStartedAt: Long = 0
    private var held: Boolean = false
    private var toggleMode: Boolean = false
    private var inFlight: Boolean = false
    private var restarts: Int = 0
    private var readyCued: Boolean = false
    private var sent: Boolean = false
    private var speechStarted: Boolean = false
    private var speechEnded: Boolean = false
    private var lastSpeechAt: Long = 0
    private var lastPartial: String = ""
    private val segments = mutableListOf<String>()
    private var partial: String = ""

    fun snapshotHeard(): String = joined()

    fun onPress(now: Long): List<Effect> {
        if (phase != Phase.IDLE) return emptyList()
        resetTurn()
        held = true
        toggleMode = false
        pressedAt = now
        turnStartedAt = now
        phase = Phase.HOLDING
        inFlight = true
        return listOf(Effect.StartRecognizer)
    }

    fun onToggle(now: Long): List<Effect> {
        return when (phase) {
            Phase.IDLE -> {
                resetTurn()
                held = true
                toggleMode = true
                pressedAt = now
                turnStartedAt = now
                phase = Phase.TOGGLE_LISTENING
                inFlight = true
                listOf(Effect.StartRecognizer)
            }
            Phase.TOGGLE_LISTENING, Phase.HOLDING -> finish(now, force = true)
            else -> emptyList()
        }
    }

    fun onReady(now: Long): List<Effect> {
        if (!listeningOpen() || readyCued) return emptyList()
        readyCued = true
        if (turnStartedAt == 0L) turnStartedAt = now
        return listOf(Effect.ReadyCue)
    }

    fun onBeginningOfSpeech(now: Long) {
        speechEnded = false
        noteSpeech(now)
    }

    fun onEndOfSpeech(now: Long) {
        speechEnded = true
        noteSpeech(now)
    }

    fun onRms(now: Long, rmsdB: Float) {
        if (!listeningOpen() || !speechStarted || speechEnded) return
        if (rmsdB >= 1.5f) lastSpeechAt = now
    }

    fun onPartial(text: String, now: Long) {
        if (text.isBlank() || !(listeningOpen() || waiting())) return
        val next = text.trim()
        if (next != lastPartial) {
            lastPartial = next
            noteSpeech(now)
        }
        partial = next
    }

    fun onFinal(text: String, now: Long): List<Effect> {
        if (sent) return emptyList()
        val piece = text.trim().ifBlank { partial }
        if (piece.isNotBlank() && segments.lastOrNull() != piece) {
            segments += piece
            partial = ""
            noteSpeech(now)
        } else {
            partial = ""
        }
        inFlight = false
        lastPartial = ""
        partial = ""
        speechEnded = false
        return when {
            waiting() -> deliverOrNothing()
            listeningOpen() -> continueOrEnd(now)
            else -> emptyList()
        }
    }

    fun onSegmentEnded(now: Long, error: Int? = null, silence: Boolean = false): List<Effect> {
        if (sent) return emptyList()
        if (listeningOpen()) {
            if (partial.isNotBlank()) {
                segments += partial
                partial = ""
                noteSpeech(now)
            }
            inFlight = false
            lastPartial = ""
            partial = ""
            speechEnded = false
            if (!speechStarted && error != null && !silence) {
                return failTurn(error)
            }
            return continueOrEnd(now)
        }
        if (waiting()) {
            inFlight = false
            if (joined().isNotBlank()) return deliverOrNothing()
            if (error != null && !silence) return failTurn(error)
            return deliverOrNothing()
        }
        return emptyList()
    }

    fun onRelease(now: Long): List<Effect> {
        if (phase != Phase.HOLDING) return emptyList()
        return finish(now, force = false)
    }

    fun onTimeout(): List<Effect> {
        if (!waiting() || sent) return emptyList()
        if (partial.isNotBlank() && segments.none { it == partial }) {
            segments += partial
            partial = ""
        }
        return deliverOrNothing()
    }

    fun onTick(now: Long): List<Effect> {
        if (!listeningOpen() || sent) return emptyList()
        if (now - turnStartedAt >= maxTurnMs) return endOpenTurn()
        if (!speechStarted && now - turnStartedAt >= startWaitMs) return endOpenTurn()
        if (speechStarted && now - lastSpeechAt >= silenceMs) return endOpenTurn()
        return emptyList()
    }

    fun onPause(): List<Effect> {
        if (phase == Phase.IDLE) return emptyList()
        val effects = mutableListOf<Effect>(Effect.Cancel)
        resetTurn()
        phase = Phase.IDLE
        return effects
    }

    private fun continueOrEnd(now: Long): List<Effect> {
        if (now - turnStartedAt >= maxTurnMs) return endOpenTurn()
        if (!speechStarted && now - turnStartedAt >= startWaitMs) return endOpenTurn()
        if (speechStarted && now - lastSpeechAt >= silenceMs) return endOpenTurn()
        if (restarts < maxRestarts) {
            restarts += 1
            inFlight = true
            lastPartial = ""
            partial = ""
            speechEnded = false
            return listOf(Effect.RestartSegment)
        }
        return emptyList()
    }

    private fun endOpenTurn(): List<Effect> {
        if (inFlight && partial.isBlank() && speechStarted) {
            phase = if (toggleMode) Phase.TOGGLE_WAITING else Phase.WAITING_FINAL
            held = false
            return listOf(Effect.StopListening)
        }
        val effects = mutableListOf<Effect>()
        if (inFlight) effects += Effect.StopListening
        effects += deliverOrNothing()
        return effects
    }

    private fun failTurn(error: Int): List<Effect> {
        sent = true
        phase = Phase.IDLE
        held = false
        inFlight = false
        return listOf(Effect.Speak(SpeechListenPolicy.recognizerError(error)))
    }

    private fun finish(now: Long, force: Boolean): List<Effect> {
        val duration = now - pressedAt
        held = false
        val effects = mutableListOf<Effect>(Effect.ReleaseCue)
        if (!force && !toggleMode && duration < minHoldMs) {
            toggleMode = true
            held = true
            phase = Phase.TOGGLE_LISTENING
            return effects
        }
        if (!inFlight) {
            effects += deliverOrNothing()
            return effects
        }
        phase = if (toggleMode) Phase.TOGGLE_WAITING else Phase.WAITING_FINAL
        effects += Effect.StopListening
        return effects
    }

    private fun deliverOrNothing(): List<Effect> {
        if (sent) return emptyList()
        sent = true
        phase = Phase.IDLE
        held = false
        inFlight = false
        val text = joined()
        return if (text.isBlank()) {
            listOf(Effect.Speak("I did not hear anything. Hold to talk and try again."))
        } else {
            listOf(Effect.Send(text))
        }
    }

    private fun joined(): String {
        val parts = segments.toMutableList()
        if (partial.isNotBlank() && parts.none { it.equals(partial, ignoreCase = true) }) {
            parts += partial
        }
        return parts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
    }

    private fun noteSpeech(now: Long) {
        speechStarted = true
        lastSpeechAt = now
    }

    private fun listeningOpen(): Boolean =
        phase == Phase.HOLDING || phase == Phase.TOGGLE_LISTENING

    private fun waiting(): Boolean =
        phase == Phase.WAITING_FINAL || phase == Phase.TOGGLE_WAITING

    private fun resetTurn() {
        segments.clear()
        partial = ""
        lastPartial = ""
        inFlight = false
        restarts = 0
        readyCued = false
        sent = false
        toggleMode = false
        held = false
        speechStarted = false
        speechEnded = false
        lastSpeechAt = 0
        turnStartedAt = 0
    }

    companion object {
        const val SILENCE_MS = 3000L
    }
}
