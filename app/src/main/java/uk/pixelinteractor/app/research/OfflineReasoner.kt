package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.JournalPolicy
import uk.pixelinteractor.app.store.StoreState

/**
 * Local thinking from the event log and the cleaned journal.
 * When Grok is unavailable, Watson speaks the steps it actually took.
 */
object OfflineReasoner {
    fun think(state: StoreState, day: String, utterance: String, grokReason: String): String {
        val topic = OfflineJudge.tokens(utterance).take(6).joinToString(" ").ifBlank { utterance.trim().ifBlank { "this" } }
        val steps = mutableListOf<String>()
        steps += "Let me think this through with you. $grokReason"
        val events = state.events.takeLast(6)
        if (events.isEmpty()) {
            steps += "First I checked the event log. There is no launch, navigation, or settings change stored yet."
        } else {
            steps += "First I checked the event log: ${events.joinToString("; ") { "${it.kind}, ${it.text}" }}."
        }
        val journal = state.journal.filter { JournalPolicy.deliberate(it.kind) }.takeLast(6)
        val notes = state.notes.filter {
            !it.text.startsWith("Guess:") && !it.text.startsWith("Deeper guess") && !it.text.startsWith("Reading answer:")
        }.takeLast(4)
        if (journal.isEmpty() && notes.isEmpty()) {
            steps += "Then I checked the journal. It has no deliberate notes, bookmarks, saved items, or research points yet."
        } else {
            val journalBits = (journal.map { it.text } + notes.map { it.text }).takeLast(4)
            steps += "Then I checked the cleaned journal: ${journalBits.joinToString(" ")}."
        }
        val list = state.lists.lastOrNull { list ->
            OfflineJudge.tokens(utterance).any { list.title.lowercase().contains(it) }
        } ?: state.lists.lastOrNull()
        val reading = state.readings.lastOrNull()
        val plan = state.dayPlan
        val answer = when {
            list != null && OfflineJudge.tokens(utterance).any { list.title.lowercase().contains(it) } ->
                "From the saved list ${list.title}, the first items are ${list.links.take(4).joinToString("; ") { it.title }}."
            reading != null && OfflineJudge.tokens(utterance).any { reading.title.lowercase().contains(it) || reading.excerpt.lowercase().contains(it) } ->
                "A stored reading on this is ${reading.title}. ${reading.excerpt.take(220)}"
            plan != null && OfflineJudge.tokens(utterance).any { plan.criteria.lowercase().contains(it) || plan.request.lowercase().contains(it) } ->
                "The held plan says ${plan.nudge.ifBlank { plan.request }}."
            state.downloads.isNotEmpty() && OfflineJudge.tokens(utterance).any { state.downloads.last().title.lowercase().contains(it) } ->
                "A saved page on this is ${state.downloads.last().title}."
            else -> null
        }
        if (answer != null) {
            steps += "Here is the answer. $answer"
        } else {
            val missing = mutableListOf<String>()
            if (journal.isEmpty() && notes.isEmpty()) missing += "no deliberate journal entries yet"
            if (state.lists.isEmpty()) missing += "no saved list"
            if (state.readings.isEmpty() && state.downloads.isEmpty()) missing += "no saved reading or page"
            if (plan == null) missing += "no held plan"
            val gap = if (missing.isEmpty()) "a matching source for $topic" else missing.joinToString(", ")
            steps += "I checked the event log, the cleaned journal, saved lists, readings, and any held plan. For $topic I still have $gap. The next useful step is to look up a first website and read it, or to say take a note if you want something kept."
        }
        return steps.joinToString(" ").take(1200)
    }

    fun converse(state: StoreState, day: String, utterance: String): String {
        return think(state, day, utterance, "Grok is not being used for this turn, so I am working from what is stored on the phone.")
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
