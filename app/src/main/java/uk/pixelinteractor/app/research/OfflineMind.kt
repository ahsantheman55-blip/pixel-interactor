package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.music.MusicRecommender
import uk.pixelinteractor.app.store.StoreState

/**
 * Local stored tracking and simple guesses.
 * This is not Grok-level reasoning, and it needs no network or key.
 */
object OfflineMind {
    fun dayTrack(state: StoreState, day: String): String {
        val journal = state.journal.filter { it.day == day }.takeLast(8)
        val turns = state.turns.filter { it.day == day }.takeLast(6)
        val enjoyed = state.enjoyments.filter { it.day == day && it.liked }.map { it.title }
        val disliked = state.enjoyments.filter { it.day == day && !it.liked }.map { it.title }
        val bits = mutableListOf("Day track for $day.")
        if (journal.isNotEmpty()) bits += "Events: ${journal.joinToString("; ") { it.text }}."
        if (turns.isNotEmpty()) bits += "Talk: ${turns.joinToString("; ") { it.text }}."
        if (enjoyed.isNotEmpty()) bits += "Enjoyed: ${enjoyed.joinToString("; ")}."
        if (disliked.isNotEmpty()) bits += "Did not enjoy: ${disliked.joinToString("; ")}."
        if (state.lastApp.isNotBlank()) bits += "Last app: ${state.lastApp}."
        return bits.joinToString(" ")
    }

    fun enjoyment(state: StoreState): String {
        val liked = state.enjoyments.filter { it.liked }.takeLast(8).map { it.title }
        val disliked = state.enjoyments.filter { !it.liked }.takeLast(8).map { it.title }
        if (liked.isEmpty() && disliked.isEmpty()) return "No enjoyed or disliked activities are stored yet."
        return "Enjoyed: ${liked.joinToString("; ").ifBlank { "none stored" }}. Did not enjoy: ${disliked.joinToString("; ").ifBlank { "none stored" }}."
    }

    fun recommend(state: StoreState): String {
        val liked = state.enjoyments.filter { it.liked }.takeLast(5).map { it.title }
        val music = MusicRecommender.recommend(liked.joinToString(" "), state.music, 3)
        val lists = state.lists.takeLast(2).map { it.title }
        val plan = state.dayPlan?.nudge.orEmpty()
        val bits = mutableListOf("Local recommendation, simpler than Grok.")
        if (liked.isNotEmpty()) bits += "Because you enjoyed ${liked.joinToString(", ")}, I would return to that kind of thing."
        if (lists.isNotEmpty()) bits += "Saved lists you can reopen: ${lists.joinToString(", ")}."
        bits += MusicRecommender.spoken(music)
        if (plan.isNotBlank()) bits += "Held plan: $plan"
        if (state.downloads.isNotEmpty()) bits += "A saved download you can hear again: ${state.downloads.last().title}."
        return bits.joinToString(" ")
    }

    fun habits(state: StoreState): String {
        if (state.habits.isEmpty()) return "No phone or app habits are stored yet."
        val top = state.habits.take(5).joinToString(" ") { habit ->
            "${habit.name} used ${habit.count} times, last on ${habit.lastDay} for ${habit.lastAction.ifBlank { "opening" }}."
        }
        return "Phone and app habits. $top ${guess(state)}"
    }

    fun guess(state: StoreState): String {
        val top = state.habits.maxByOrNull { it.count } ?: return "I cannot guess a habit yet."
        val liked = state.enjoyments.lastOrNull { it.liked }?.title
        val rules = state.dailyRules
        val guess = when {
            top.name.contains("youtube", true) -> "YouTube is opened often. A simple guess is that listening or searching is a regular habit, not that I can read watch history."
            top.count >= 5 -> "${top.name} is opened often. A simple guess is that this app is part of the day's routine."
            liked != null -> "A simple guess is that recent enjoyment of $liked is shaping what you open next."
            else -> "A simple guess is that ${top.name} is the current focus."
        }
        val lifestyle = listOfNotNull(
            rules.takeIf { it.isNotBlank() }?.let { "Today's rules: $it." },
            state.notes.lastOrNull()?.text?.let { "Latest note: $it." },
            state.lastPlace.takeIf { it.isNotBlank() }?.let { "Last place: $it." }
        ).joinToString(" ")
        return "$guess $lifestyle".trim()
    }
}
