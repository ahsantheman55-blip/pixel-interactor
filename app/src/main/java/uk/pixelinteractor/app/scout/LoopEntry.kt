package uk.pixelinteractor.app.scout

object LoopEntry {
    data class Heard(
        val accepted: Boolean,
        val turn: LoopDictation.Turn,
        val cleaned: String
    )

    fun spoken(
        session: LoopDictation,
        raw: String,
        resultsOpen: Boolean = false,
        mediaPlaying: Boolean = false,
        expected: Boolean = false
    ): Heard {
        val cleaned = LoopClean.clean(LoopPunct.spoken(raw))
        if (cleaned.isBlank()) {
            return Heard(false, LoopDictation.Turn(LoopDictation.Kind.IGNORE), cleaned)
        }
        val allowed = session.dictating() ||
            LoopGate.accepts(cleaned, expected, mediaPlaying, resultsOpen) ||
            LoopGate.isCommandPhrase(cleaned) ||
            LoopPunct.isHelloFullStop(cleaned) ||
            LoopPunct.isResearchAsk(cleaned) ||
            LoopPunct.hasEndAll(cleaned) ||
            LoopPunct.isCancel(cleaned)
        if (!allowed) {
            return Heard(false, LoopDictation.Turn(LoopDictation.Kind.IGNORE), cleaned)
        }
        val turn = session.ingest(cleaned, spoken = true, resultsOpenNow = resultsOpen, mediaPlaying = mediaPlaying)
        return Heard(true, turn, cleaned)
    }

    fun typed(session: LoopDictation, raw: String, resultsOpen: Boolean = false): Heard {
        val cleaned = LoopClean.clean(LoopPunct.spoken(raw))
        val turn = session.ingest(cleaned, spoken = false, resultsOpenNow = resultsOpen, mediaPlaying = false)
        return Heard(true, turn, cleaned)
    }
}
