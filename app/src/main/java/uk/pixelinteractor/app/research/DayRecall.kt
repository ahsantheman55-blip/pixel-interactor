package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.StoreState

/**
 * Offline recall from what is already on the phone.
 * This is stored memory, not Grok-style reasoning.
 * It does not need a network or a Grok key.
 */
object DayRecall {
    fun context(state: StoreState, day: String): String = horizon(state, days = listOf(day), label = "today")

    fun week(state: StoreState, days: List<String>): String = horizon(state, days, "this week")

    fun project(state: StoreState, query: String): String {
        val needle = query.lowercase().trim()
        val bits = mutableListOf<String>()
        val plan = (state.plans + listOfNotNull(state.dayPlan)).lastOrNull {
            needle.isBlank() ||
                it.discipline.contains(needle, true) ||
                it.criteria.contains(needle, true) ||
                it.request.contains(needle, true)
        }
        if (plan != null) {
            bits += "Project plan from ${plan.day}: ${plan.nudge.ifBlank { plan.request }}."
            val next = plan.instructions.getOrNull(plan.instructionIndex)
            if (!next.isNullOrBlank()) bits += "Next instruction: $next."
        }
        val session = state.sessions.lastOrNull {
            needle.isBlank() || it.discipline.contains(needle, true) || it.criteria.contains(needle, true)
        }
        if (session != null) {
            bits += "Project ${session.discipline}: ${session.criteria}. Now at ${session.items.getOrNull(session.index)?.title.orEmpty()}."
        }
        val list = state.lists.lastOrNull { needle.isBlank() || it.title.contains(needle, true) }
        if (list != null) {
            bits += "Saved list ${list.title}: ${list.links.joinToString("; ") { it.title }}."
        }
        val notes = state.notes.filter { needle.isBlank() || it.text.contains(needle, true) }.takeLast(6)
        if (notes.isNotEmpty()) bits += "Notes: ${notes.joinToString(" ") { it.text }}."
        return bits.joinToString(" ").ifBlank { "No stored project matches that name." }
    }

    fun offlineAnswer(state: StoreState, day: String, request: String): String {
        val recalled = context(state, day)
        val week = week(state, recentDays(day))
        val project = project(state, request)
        return "Offline fallback for $request. $project".take(400)
    }

    private fun horizon(state: StoreState, days: List<String>, label: String): String {
        val bits = mutableListOf<String>()
        val journal = state.journal.filter { it.day in days && uk.pixelinteractor.app.store.JournalPolicy.deliberate(it.kind) }.takeLast(8)
        if (journal.isNotEmpty()) bits += "Journal: ${journal.joinToString(" ") { it.text }}."
        state.dayPlan?.let { plan ->
            bits += "Held plan from ${plan.day}: ${plan.nudge.ifBlank { plan.request }}."
        }
        val session = state.sessions.firstOrNull { it.id == state.activeSessionId } ?: state.sessions.lastOrNull()
        if (session != null) {
            bits += "Current research: ${session.criteria}. ${session.items.getOrNull(session.index)?.title.orEmpty()}."
        }
        if (state.lists.isNotEmpty()) bits += "Saved lists: ${state.lists.takeLast(6).joinToString("; ") { it.title }}."
        val notes = state.notes.filter {
            it.day in days &&
                !it.text.startsWith("Guess:") &&
                !it.text.startsWith("Deeper guess") &&
                !it.text.startsWith("Reading answer:")
        }.takeLast(8)
        if (notes.isNotEmpty()) bits += "Notes: ${notes.joinToString(" ") { it.text }}."
        if (state.downloads.isNotEmpty()) bits += "Downloads: ${state.downloads.takeLast(4).joinToString("; ") { it.title }}."
        if (state.lastPlace.isNotBlank()) bits += "Last place: ${state.lastPlace}."
        return bits.joinToString(" ").ifBlank { "Nothing stored for $label yet." }
    }

    private fun recentDays(today: String): List<String> {
        return try {
            val format = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.UK)
            val cal = java.util.Calendar.getInstance()
            cal.time = format.parse(today) ?: return listOf(today)
            (0..6).map {
                val day = format.format(cal.time)
                cal.add(java.util.Calendar.DATE, -1)
                day
            }
        } catch (_: Exception) {
            listOf(today)
        }
    }
}
