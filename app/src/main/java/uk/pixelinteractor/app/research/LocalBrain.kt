package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.ShortItem

/**
 * Local extractive helpers only. Watson 0.8.5 does not call Gemini Nano.
 */
object LocalBrain {
    fun brief(topic: String, items: List<ShortItem>, pages: List<String> = emptyList()): String {
        return ResearchBrief.spoken(topic, items)
    }

    fun answer(question: String, brief: String, pages: List<String>): String {
        return ResearchBrief.answer(question, brief, pages)
    }

    fun summariseOne(site: String, reply: String): String {
        return NanoFallback.localSummary(site, reply)
    }

    fun compareSummaries(summaries: Map<String, String>): String {
        return NanoFallback.localCompare(summaries)
    }

    fun shapePrompt(topic: String, answers: List<String>): String {
        return "Please answer clearly for a blind British user. Topic: $topic. ${answers.joinToString(" ")}".trim()
    }
}
