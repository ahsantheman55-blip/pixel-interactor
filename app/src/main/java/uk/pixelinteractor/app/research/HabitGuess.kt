package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.StoreState

data class HabitGuessResult(
    val note: String,
    val important: Boolean,
    val spoken: String = "",
    val evidence: List<String> = emptyList()
)

/**
 * Deeper offline analysis of why an app may be avoided or disliked.
 * Uses stored lifestyle context, interaction patterns, and research history.
 * This is not a large on-device language model.
 */
object HabitGuess {
    fun guesses(state: StoreState, today: String): List<HabitGuessResult> {
        val results = mutableListOf<HabitGuessResult>()
        val disliked = state.enjoyments.filter { !it.liked }
        val liked = state.enjoyments.filter { it.liked }
        for (habit in state.habits) {
            val evidence = mutableListOf<String>()
            val name = habit.name
            val staleDays = daysBetween(habit.lastDay, today)
            val relatedDislikes = disliked.filter { matches(name, it.title) }
            val relatedLikes = liked.filter { matches(name, it.title) }
            val trouble = state.journal.filter {
                it.kind == "app" && it.text.contains(name, true) ||
                    it.text.contains("trouble", true) && it.text.contains(name, true)
            }
            val research = (state.sessions + emptyList()).filter {
                matches(name, it.criteria) || matches(name, it.discipline) ||
                    it.notes.contains(name, true)
            } + state.plans.filter { matches(name, it.criteria) || matches(name, it.request) }.map {
                // keep type usage simple by converting below
                uk.pixelinteractor.app.store.ResearchSession(it.day, it.discipline, it.criteria, it.items, notes = it.nudge)
            }
            val notes = state.notes.filter { matches(name, it.text) }
            val turns = state.turns.filter { matches(name, it.text) }
            val rules = state.dailyRules

            if (habit.count > 0) evidence += "Opened ${habit.count} times, last on ${habit.lastDay.ifBlank { "an unknown day" }}."
            if (staleDays >= 3) evidence += "Not visited for about $staleDays days."
            if (relatedDislikes.isNotEmpty()) evidence += "Marked not enjoyed: ${relatedDislikes.joinToString { it.title }}."
            if (relatedLikes.isNotEmpty()) evidence += "Earlier enjoyment: ${relatedLikes.takeLast(2).joinToString { it.title }}."
            if (trouble.isNotEmpty()) evidence += "Journal trouble or visits: ${trouble.takeLast(3).joinToString { it.text }}."
            if (research.isNotEmpty()) evidence += "Research history mentions this app or its subject."
            if (notes.isNotEmpty()) evidence += "Notes mention it: ${notes.takeLast(2).joinToString { it.text.take(80) }}."
            if (turns.any { it.text.contains("lost", true) || it.text.contains("trouble", true) }) {
                evidence += "Conversation includes being lost or in trouble around this app."
            }
            if (rules.isNotBlank()) evidence += "Today's rules: $rules."
            if (state.lastPlace.isNotBlank()) evidence += "Last research place: ${state.lastPlace}."

            val avoid = staleDays >= 3 && habit.count >= 2 || relatedDislikes.isNotEmpty()
            if (!avoid && evidence.size < 3) continue

            val reasons = mutableListOf<String>()
            if (relatedDislikes.isNotEmpty()) {
                reasons += "he marked a related activity as not enjoyed"
            }
            if (trouble.any { it.text.contains("trouble", true) } || turns.any { it.text.contains("trouble", true) }) {
                reasons += "the journal or conversation records trouble in or around the app"
            }
            if (research.isNotEmpty()) {
                reasons += "research history suggests the app or its subject needed extra help"
            }
            if (staleDays >= 3 && habit.count >= 3) {
                reasons += "a previously regular app has gone quiet, which can mean the routine changed or the app became awkward"
            }
            if (notes.any { it.text.contains("hard", true) || it.text.contains("inaccessible", true) || it.text.contains("lost", true) }) {
                reasons += "stored notes describe difficulty, inaccessibility, or being lost"
            }
            if (rules.contains("quiet", true) || rules.contains("simple", true)) {
                reasons += "today's rules ask for quieter or simpler help, so a busy app may be left alone"
            }
            if (reasons.isEmpty()) {
                reasons += "the stored pattern is thinner than usual, so the guess stays cautious"
            }

            val important = (habit.count >= 8 && staleDays >= 3) ||
                (relatedDislikes.isNotEmpty() && habit.count >= 5) ||
                trouble.any { it.text.contains("trouble", true) } && staleDays >= 2
            val note = "Deeper guess for $name: he may avoid or dislike it because ${reasons.joinToString("; ")}. Evidence: ${evidence.joinToString(" ")}"
            results += HabitGuessResult(note, important, if (important) note else "", evidence)
        }
        return results
    }

    private fun matches(app: String, text: String): Boolean {
        val a = app.lowercase()
        val t = text.lowercase()
        if (a.isBlank() || t.isBlank()) return false
        val short = a.substringAfterLast('.')
        return t.contains(a) || short.length > 3 && t.contains(short)
    }

    private fun daysBetween(from: String, to: String): Int {
        if (from.isBlank() || to.isBlank()) return 0
        return try {
            val format = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.UK)
            val start = format.parse(from) ?: return 0
            val end = format.parse(to) ?: return 0
            ((end.time - start.time) / (24 * 60 * 60 * 1000L)).toInt().coerceAtLeast(0)
        } catch (_: Exception) {
            0
        }
    }
}
