package uk.pixelinteractor.app.scout

class LoopDictation {
    enum class Mode { COMMAND, DICTATION, PREFERENCE, NOTE, REFINE, QUESTION }

    enum class Kind {
        IGNORE, SPEAK, COMMAND, SEARCH, NEWS, ENTERTAINMENT, CURATOR, NOTE, REFINE, IMMEDIATE, DISCARD, GREET
    }

    data class Turn(
        val kind: Kind,
        val text: String = "",
        val speak: String = "",
        val mode: Mode = Mode.COMMAND,
        val news: Boolean = false,
        val entertainment: Boolean = false,
        val short: Boolean = false,
        val lengthy: Boolean = false,
        val preference: String = "",
        val immediate: Boolean = false
    )

    var mode: Mode = Mode.COMMAND
        private set
    var buffer: String = ""
        private set
    var preference: String = ""
        private set
    var opener: String = ""
        private set
    var shortMode: Boolean = false
        private set
    var lengthyMode: Boolean = false
        private set
    var lastSearch: SearchQuery.Built? = null
    var resultsOpen: Boolean = false
    private var reminderSpoken = false
    private var kindAsks = 0

    fun dictating(): Boolean = mode != Mode.COMMAND

    fun resetTurn() {
        buffer = ""
        reminderSpoken = false
        if (mode != Mode.QUESTION && mode != Mode.PREFERENCE) {
            mode = Mode.COMMAND
            opener = ""
        }
    }

    fun silenceReminder(): String? {
        if (!dictating() || reminderSpoken) return null
        reminderSpoken = true
        return "Say end all to search, or scratch that to cancel."
    }

    fun noteSpeech() {
        reminderSpoken = false
    }

    fun submitTyped(): Turn {
        if (!dictating()) return Turn(Kind.IGNORE, mode = mode)
        return finish(buffer + " end all")
    }

    fun discardTyped(): Turn {
        if (!dictating() && buffer.isBlank()) return Turn(Kind.SPEAK, speak = "There is no request to discard.", mode = mode)
        return discard()
    }

    fun ingest(raw: String, spoken: Boolean, resultsOpenNow: Boolean, mediaPlaying: Boolean): Turn {
        val turns = ingestAll(raw, spoken, resultsOpenNow, mediaPlaying)
        return turns.lastOrNull() ?: Turn(Kind.IGNORE, mode = mode)
    }

    fun ingestAll(raw: String, spoken: Boolean, resultsOpenNow: Boolean, mediaPlaying: Boolean): List<Turn> {
        resultsOpen = resultsOpenNow
        val treatStops = dictating() || LoopPunct.hasFullStop(raw) || raw.contains('.') || raw.contains('。')
        val pieces = LoopPunct.parts(raw, treatStops)
        if (pieces.isEmpty()) return listOf(Turn(Kind.IGNORE, mode = mode))
        return pieces.map { piece -> ingestOne(piece, spoken, mediaPlaying) }
    }

    private fun ingestOne(raw: String, spoken: Boolean, mediaPlaying: Boolean): Turn {
        val cleaned = LoopClean.clean(LoopPunct.dictationForm(raw, treatStops = true))
        if (cleaned.isBlank()) return Turn(Kind.IGNORE, mode = mode)
        noteSpeech()
        if (LoopPunct.isCancel(cleaned) && dictating()) return discard()
        if (LoopPunct.normal(cleaned) == "stop") {
            return Turn(Kind.COMMAND, text = "stop", mode = mode)
        }
        if (mode == Mode.COMMAND) return commandTurn(cleaned, spoken, mediaPlaying)
        return collect(cleaned)
    }

    private fun commandTurn(cleaned: String, spoken: Boolean, mediaPlaying: Boolean): Turn {
        val normal = LoopPunct.normal(cleaned)
        if (LoopPunct.isHelloFullStop(cleaned) || LoopPunct.normal(cleaned) == "hello watson" || LoopPunct.normal(cleaned) == "hello dr watson") {
            return Turn(Kind.GREET, speak = "Hello. Go ahead.", mode = Mode.COMMAND)
        }
        if (LoopPunct.isResearchAsk(cleaned)) {
            mode = Mode.PREFERENCE
            kindAsks += 1
            val ask = when (kindAsks % 3) {
                1 -> "What kind of research?"
                2 -> "What sort of research do you want?"
                else -> "Which kind of research?"
            }
            return Turn(Kind.SPEAK, speak = ask, mode = mode)
        }
        if (normal == "leave lengthy mode" || normal == "i'm moving on" || normal == "im moving on" || normal == "finish lengthy") {
            lengthyMode = false
            return Turn(Kind.COMMAND, text = cleaned, mode = Mode.COMMAND)
        }
        if (resultsOpen && SearchQuery.isImmediateRefine(cleaned)) {
            return Turn(Kind.IMMEDIATE, text = cleaned, mode = Mode.COMMAND, immediate = true)
        }
        if (resultsOpen && SearchQuery.isStandaloneOperator(cleaned) && !LoopPunct.hasEndAll(cleaned)) {
            mode = Mode.REFINE
            buffer = LoopPunct.stripTerminators(cleaned)
            return Turn(Kind.SPEAK, speak = "", mode = mode)
        }
        if (resultsOpen && SearchQuery.isStandaloneOperator(cleaned) && LoopPunct.hasEndAll(cleaned)) {
            return Turn(Kind.REFINE, text = LoopPunct.stripTerminators(cleaned), mode = Mode.COMMAND)
        }
        if (normal.startsWith("remember that") || normal == "remember that") {
            mode = Mode.NOTE
            buffer = LoopPunct.stripTerminators(cleaned.removePrefix("remember that").removePrefix("Remember that").trim())
            if (LoopPunct.hasEndAll(cleaned) && buffer.isNotBlank()) {
                val note = buffer
                resetTurn()
                return Turn(Kind.NOTE, text = note, mode = Mode.COMMAND)
            }
            return Turn(Kind.SPEAK, speak = "", mode = mode)
        }
        val length = lengthPrefix(normal)
        val open = LoopGate.opener(length.rest) ?: if (length.short || length.lengthy) "search" else null
        if (open != null) {
            shortMode = length.short
            if (length.lengthy) lengthyMode = true
            opener = open
            val body = LoopPunct.stripTerminators(stripLengthAndOpener(cleaned, length, open))
            if (LoopPunct.hasEndAll(cleaned)) {
                return submitSearch(body.ifBlank { LoopPunct.stripTerminators(cleaned) }, open)
            }
            mode = Mode.DICTATION
            buffer = body
            return Turn(Kind.SPEAK, speak = "", mode = mode)
        }
        if (preference.isNotBlank() && mode == Mode.COMMAND && !LoopGate.isCommandPhrase(cleaned) && LoopPunct.hasEndAll(cleaned)) {
            return submitSearch(LoopPunct.stripTerminators(cleaned), "search")
        }
        return Turn(Kind.COMMAND, text = cleaned, mode = Mode.COMMAND)
    }

    private fun collect(cleaned: String): Turn {
        if (LoopPunct.isCancel(cleaned)) return discard()
        val piece = LoopPunct.stripTerminators(cleaned)
        if (piece.isNotBlank()) buffer = listOf(buffer, piece).filter { it.isNotBlank() }.joinToString(" ")
        return when (mode) {
            Mode.PREFERENCE -> {
                if (LoopPunct.hasEndAll(cleaned)) {
                    submitSearch(buffer.trim(), "search")
                } else if (LoopPunct.hasFullStop(cleaned)) {
                    preference = buffer.trim()
                    buffer = ""
                    mode = Mode.QUESTION
                    Turn(Kind.SPEAK, speak = "", mode = mode, preference = preference)
                } else Turn(Kind.SPEAK, speak = "", mode = mode)
            }
            Mode.QUESTION, Mode.DICTATION -> {
                if (LoopPunct.hasEndAll(cleaned)) submitSearch(buffer, opener.ifBlank { "search" })
                else Turn(Kind.SPEAK, speak = "", mode = mode)
            }
            Mode.NOTE -> {
                if (LoopPunct.hasEndAll(cleaned)) {
                    val note = buffer
                    resetTurn()
                    Turn(Kind.NOTE, text = note, mode = Mode.COMMAND)
                } else Turn(Kind.SPEAK, speak = "", mode = mode)
            }
            Mode.REFINE -> {
                if (LoopPunct.hasEndAll(cleaned)) {
                    val text = buffer
                    resetTurn()
                    Turn(Kind.REFINE, text = text, mode = Mode.COMMAND)
                } else Turn(Kind.SPEAK, speak = "", mode = mode)
            }
            Mode.COMMAND -> Turn(Kind.COMMAND, text = cleaned, mode = mode)
        }
    }

    private fun finish(raw: String): Turn = collect(raw)

    private fun submitSearch(body: String, open: String): Turn {
        val kind = when (open) {
            "news" -> Kind.NEWS
            "entertainment" -> Kind.ENTERTAINMENT
            "curator" -> Kind.CURATOR
            else -> Kind.SEARCH
        }
        val text = body.trim()
        val turn = Turn(
            kind = kind,
            text = text,
            speak = "",
            mode = Mode.COMMAND,
            news = open == "news",
            entertainment = open == "entertainment",
            short = shortMode,
            lengthy = lengthyMode,
            preference = preference
        )
        buffer = ""
        mode = if (preference.isNotBlank()) Mode.COMMAND else Mode.COMMAND
        opener = ""
        shortMode = false
        reminderSpoken = false
        return turn
    }

    private fun discard(): Turn {
        buffer = ""
        reminderSpoken = false
        mode = Mode.COMMAND
        opener = ""
        return Turn(Kind.DISCARD, speak = "Request discarded.", mode = Mode.COMMAND)
    }

    private data class Length(val short: Boolean, val lengthy: Boolean, val rest: String)

    private fun lengthPrefix(normal: String): Length {
        return when {
            normal == "short" || normal.startsWith("short ") -> Length(true, false, normal.removePrefix("short").trim())
            normal == "lengthy" || normal.startsWith("lengthy ") -> Length(false, true, normal.removePrefix("lengthy").trim())
            else -> Length(false, false, normal)
        }
    }

    private fun stripLengthAndOpener(raw: String, length: Length, open: String): String {
        var text = raw.trim()
        if (length.short) text = text.replace(Regex("""(?i)^short\s*"""), "")
        if (length.lengthy) text = text.replace(Regex("""(?i)^lengthy\s*"""), "")
        val aliases = when (open) {
            "curator" -> listOf("curator", "curate a", "curate")
            "entertainment" -> listOf("entertainment", "entertain")
            else -> listOf(open)
        }
        for (alias in aliases.sortedByDescending { it.length }) {
            if (text.equals(alias, true)) return ""
            if (text.lowercase().startsWith("$alias ")) return text.substring(alias.length).trim().trimStart(',').trim()
            if (text.lowercase().startsWith("$alias,")) return text.substring(alias.length + 1).trim()
        }
        return text
    }
}
