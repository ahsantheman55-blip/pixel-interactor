package uk.pixelinteractor.app.scout

object LoopEntry {
    data class Heard(
        val accepted: Boolean,
        val turn: LoopDictation.Turn,
        val cleaned: String,
        val turns: List<LoopDictation.Turn> = emptyList()
    )

    fun spoken(
        session: LoopDictation,
        raw: String,
        resultsOpen: Boolean = false,
        mediaPlaying: Boolean = false,
        expected: Boolean = false
    ): Heard {
        val treatStops = session.dictating() || LoopPunct.hasFullStop(raw) || raw.contains('.') || raw.contains('。')
        val cleaned = LoopClean.clean(LoopPunct.dictationForm(raw, treatStops))
        if (cleaned.isBlank()) {
            return Heard(false, LoopDictation.Turn(LoopDictation.Kind.IGNORE), cleaned)
        }
        val commandish = LoopPunct.commandForm(raw)
        val allowed = session.dictating() ||
            LoopGate.accepts(commandish, expected, mediaPlaying, resultsOpen) ||
            LoopGate.isCommandPhrase(commandish) ||
            LoopPunct.isHelloFullStop(raw) ||
            LoopPunct.isResearchAsk(raw) ||
            LoopPunct.hasEndAll(raw) ||
            LoopPunct.isCancel(raw) ||
            LoopPunct.isInterrupt(raw)
        if (!allowed) {
            return Heard(false, LoopDictation.Turn(LoopDictation.Kind.IGNORE), cleaned)
        }
        val turns = session.ingestAll(raw, spoken = true, resultsOpenNow = resultsOpen, mediaPlaying = mediaPlaying)
        return Heard(true, turns.last(), cleaned, turns)
    }

    fun typed(session: LoopDictation, raw: String, resultsOpen: Boolean = false): Heard {
        val cleaned = LoopClean.clean(LoopPunct.dictationForm(raw, treatStops = true))
        val turns = session.ingestAll(raw, spoken = false, resultsOpenNow = resultsOpen, mediaPlaying = false)
        return Heard(true, turns.last(), cleaned, turns)
    }
}
