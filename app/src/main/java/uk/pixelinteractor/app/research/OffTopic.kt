package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.StoreState

object OffTopic {
    fun isOffTopic(state: StoreState, utterance: String): Boolean {
        val plan = state.dayPlan ?: return false
        val topicWords = OfflineJudge.tokens(plan.criteria + " " + plan.discipline + " " + plan.request)
        if (topicWords.isEmpty()) return false
        val said = OfflineJudge.tokens(utterance)
        if (said.isEmpty()) return false
        if (ResearchPhrases.looksLikeResearch(utterance)) {
            return topicWords.none { word -> utterance.lowercase().contains(word) }
        }
        return said.none { it in topicWords } && utterance.split(" ").size >= 4
    }

    fun wayBack(state: StoreState): String {
        val plan = state.dayPlan
        val topic = plan?.criteria ?: plan?.discipline ?: state.activeSessionId
        val next = plan?.instructions?.getOrNull(plan.instructionIndex)
            ?: plan?.items?.firstOrNull()?.title
            ?: "the last saved list"
        return "That sounds off topic. To get back, return to $topic. A practical next step is $next. Say follow the plan, carry on with that research, or recall the saved list."
    }
}
