package uk.pixelinteractor.app.talk

import uk.pixelinteractor.app.research.CommandMatch
import uk.pixelinteractor.app.scout.LoopClean
import uk.pixelinteractor.app.scout.LoopPunct

object SpokenRoute {
    enum class Mode { WATSON, PHONE, RESOURCE, CURATION, ASK }

    data class State(
        val phone: Boolean = false,
        val resource: Boolean = false,
        val curation: Boolean = false,
        val ask: Boolean = false
    )

    data class Decision(
        val mode: Mode,
        val text: String,
        val owner: String
    )

    fun modeOf(state: State): Mode = when {
        state.ask -> Mode.ASK
        state.phone -> Mode.PHONE
        state.resource -> Mode.RESOURCE
        state.curation -> Mode.CURATION
        else -> Mode.WATSON
    }

    fun decide(raw: String, state: State): Decision {
        val routed = ModeRouter.route(
            raw,
            ModeRouter.State(
                mode = when {
                    state.phone -> ModeRouter.Mode.APPLICATION
                    state.curation || state.resource -> ModeRouter.Mode.RESEARCH
                    else -> ModeRouter.Mode.FREE
                },
                listing = state.phone,
                curation = state.curation
            )
        )
        val cleaned = LoopPunct.commandForm(LoopClean.clean(CommandMatch.unwrap(raw)))
        if (routed.step != "free") {
            return Decision(modeOf(state), cleaned, routed.action)
        }
        val lower = LoopPunct.normal(cleaned)
        val mode = modeOf(state)
        val owner = when (mode) {
            Mode.ASK -> "ask"
            Mode.PHONE -> when {
                lower in setOf("help", "stop", "back to watson", "end phone navigation") -> "watson"
                lower.startsWith("ask ") || lower == "bring this back" || lower.startsWith("follow ") -> "watson"
                else -> "phone"
            }
            Mode.RESOURCE -> if (
                lower == "next" || lower == "previous" || lower == "back to the list" ||
                lower.startsWith("open ") || lower.startsWith("keep ") ||
                lower == "only pdfs" || lower == "only audio" || lower == "only videos"
            ) "resource" else "watson"
            Mode.CURATION -> if (
                lower.startsWith("keep ") || lower.startsWith("drop ") || lower.startsWith("why ") ||
                lower.startsWith("put ") || lower == "next five" || lower == "what have i got"
            ) "curation" else "watson"
            Mode.WATSON -> when {
                lower == "back to watson" || lower == "back to the list" || lower == "open this in the youtube app" -> "watson094"
                lower == "back to research" -> "legacy"
                lower.startsWith("add ") && lower.contains("playlist") -> "legacy"
                lower.startsWith("remove this from") -> "legacy"
                lower.startsWith("open ") || lower.startsWith("keep ") -> "legacy"
                lower in setOf("next", "previous", "go back", "stop", "help", "read", "keep reading") -> "legacy"
                else -> "watson"
            }
        }
        return Decision(mode, cleaned, owner)
    }
}
