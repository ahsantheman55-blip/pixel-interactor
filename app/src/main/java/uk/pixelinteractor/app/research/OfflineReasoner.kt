package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.StoreState

/**
 * Local conversation from stored context.
 * This answers the request. It does not dump the whole day back at him.
 */
object OfflineReasoner {
    fun converse(state: StoreState, day: String, utterance: String): String {
        val topic = OfflineJudge.tokens(utterance).take(6).joinToString(" ").ifBlank { utterance.trim() }
        val bits = mutableListOf<String>()
        val list = state.lists.lastOrNull { list ->
            OfflineJudge.tokens(utterance).any { list.title.lowercase().contains(it) }
        }
        val plan = state.dayPlan
        val note = state.notes.lastOrNull { note ->
            !note.text.startsWith("Guess:") && !note.text.startsWith("Deeper guess") &&
                OfflineJudge.tokens(utterance).any { note.text.lowercase().contains(it) }
        }
        val reading = state.readings.lastOrNull { item ->
            OfflineJudge.tokens(utterance).any { item.title.lowercase().contains(it) }
        }
        if (list != null) {
            bits += "From the saved list ${list.title}: ${list.links.take(5).joinToString("; ") { it.title }}."
        }
        if (plan != null && OfflineJudge.tokens(utterance).any { plan.criteria.lowercase().contains(it) || plan.request.lowercase().contains(it) }) {
            bits += "The held plan says: ${plan.nudge.ifBlank { plan.request }}."
            val next = plan.instructions.getOrNull(plan.instructionIndex) ?: plan.steps.firstOrNull()
            if (!next.isNullOrBlank()) bits += "Next step: $next."
        }
        if (note != null) bits += "A stored note says: ${note.text}."
        if (reading != null) bits += "A stored reading is ${reading.title}. ${reading.excerpt.take(240)}"
        if (bits.isEmpty()) {
            val recent = state.notes.filter { it.day == day && !it.text.startsWith("Guess:") }.takeLast(2)
            if (recent.isNotEmpty()) bits += "I have no direct match for $topic. Recent notes: ${recent.joinToString(" ") { it.text }}."
            else bits += "I have no stored answer for $topic yet. Say study, then the subject, or ask me to read a saved list."
        } else {
            bits += "That is the local answer for $topic."
        }
        return bits.joinToString(" ").take(700)
    }

    fun widerPlan(state: StoreState, day: String, appHint: String): String {
        val next = state.dayPlan?.instructions?.getOrNull(state.dayPlan.instructionIndex)
            ?: state.explore.items.getOrNull(state.explore.index)?.title
            ?: state.sessions.lastOrNull()?.items?.firstOrNull()?.title
            ?: state.lists.lastOrNull()?.title
        val place = state.lastPlace.ifBlank { appHint.ifBlank { "no current place stored" } }
        val step = if (!next.isNullOrBlank()) "Next step: return to $next." else "Next step: say what you want to study or read."
        return "Where things stand: $place. $step"
    }
}
