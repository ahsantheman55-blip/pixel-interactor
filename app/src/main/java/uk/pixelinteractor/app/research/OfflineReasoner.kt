package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.StoreState

/**
 * Chunky local conversation from stored context.
 * This is not a large on-device language model, and it needs no network or key.
 */
object OfflineReasoner {
    fun converse(state: StoreState, day: String, utterance: String): String {
        val topic = OfflineJudge.tokens(utterance).take(6).joinToString(" ").ifBlank { "this" }
        val bits = mutableListOf<String>()
        bits += "I am using local reasoning from what is stored on the phone."
        bits += DayRecall.context(state, day)
        val list = state.lists.lastOrNull { list ->
            OfflineJudge.tokens(utterance).any { list.title.lowercase().contains(it) }
        }
        if (list != null) {
            bits += "A matching saved list is ${list.title}, with ${list.links.size} items. The first is ${list.links.firstOrNull()?.title.orEmpty()}."
        }
        val plan = state.dayPlan
        if (plan != null) {
            bits += "The held plan says: ${plan.nudge.ifBlank { plan.request }}."
            val next = plan.instructions.getOrNull(plan.instructionIndex) ?: plan.steps.firstOrNull()
            if (!next.isNullOrBlank()) bits += "A practical next step is: $next."
        }
        val note = state.notes.lastOrNull { note ->
            OfflineJudge.tokens(utterance).any { note.text.lowercase().contains(it) }
        } ?: state.notes.lastOrNull()
        if (note != null) bits += "A stored note says: ${note.text}."
        bits += OfflineMind.recommend(state)
        bits += "On $topic, I can stay with the stored plan, reopen a saved list, or wait if you want Grok later."
        return bits.joinToString(" ")
    }

    fun widerPlan(state: StoreState, day: String, appHint: String): String {
        val bits = mutableListOf("What's the plan?")
        bits += DayRecall.context(state, day)
        bits += OfflineMind.dayTrack(state, day)
        if (appHint.isNotBlank()) bits += "Current app hint: $appHint."
        val next = state.dayPlan?.instructions?.getOrNull(state.dayPlan.instructionIndex)
            ?: state.sessions.lastOrNull()?.items?.firstOrNull()?.title
            ?: state.lists.lastOrNull()?.title
        bits += if (!next.isNullOrBlank()) {
            "A practical next step is to return to $next."
        } else {
            "A practical next step is to say what you want to do, or ask where things stand."
        }
        return bits.joinToString(" ")
    }
}
