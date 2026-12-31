package uk.pixelinteractor.app.scout

object ListenFilter {
    fun accept(
        text: String,
        interruptListen: Boolean,
        lastSpoken: String,
        command: Boolean,
        overlappedTalkBack: Boolean,
        dictationCommit: Boolean = false
    ): String? {
        val cleaned = LoopClean.clean(text)
        if (cleaned.isBlank()) return null
        if (dictationCommit) return cleaned
        if (interruptListen) {
            if (!LoopPunct.isInterrupt(cleaned)) return null
            if (ScoutListenMachine.matchesLastSpoken(cleaned, lastSpoken)) return null
            return cleaned
        }
        if (overlappedTalkBack && !command) return null
        if (ScoutListenMachine.isTalkBackPhrase(cleaned) || ScoutListenMachine.isUiLabel(cleaned)) return null
        if (!command && ScoutListenMachine.matchesLastSpoken(cleaned, lastSpoken)) return null
        return cleaned
    }
}
