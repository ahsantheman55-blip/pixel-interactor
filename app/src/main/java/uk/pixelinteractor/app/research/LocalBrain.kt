package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.ShortItem
import java.util.concurrent.TimeUnit

/**
 * On-device reasoning. Gemini Nano is used only when ML Kit and AICore report
 * the model available. Otherwise extractive Q&A is used. No crash if AICore is missing.
 */
object LocalBrain {
    @Volatile var nanoCompiledIn: Boolean = true
        private set
    @Volatile var lastEngine: String = "extractive"
        private set

    fun brief(topic: String, items: List<ShortItem>, pages: List<String> = emptyList()): String {
        val structured = ResearchBrief.spoken(topic, items)
        val nano = tryNano(
            "Write a short spoken research brief for a blind British user about $topic. " +
                "Sources: ${items.take(8).joinToString { it.title }}. Pages: ${pages.take(2).joinToString(" ").take(1200)}"
        )
        lastEngine = if (nano != null) "gemini-nano" else "extractive"
        return if (!nano.isNullOrBlank()) "$structured $nano" else structured
    }

    fun answer(question: String, brief: String, pages: List<String>): String {
        val nano = tryNano(
            "Answer briefly for a blind British user. Question: $question. Brief: $brief. Pages: ${pages.joinToString(" ").take(1800)}"
        )
        lastEngine = if (nano != null) "gemini-nano" else "extractive"
        return nano?.takeIf { it.isNotBlank() } ?: ResearchBrief.answer(question, brief, pages)
    }

    private fun tryNano(prompt: String): String? {
        return try {
            val model = com.google.mlkit.genai.prompt.Generation.getClient()
            val futures = com.google.mlkit.genai.prompt.java.GenerativeModelFutures.from(model)
            val status = futures.checkStatus().get(3, TimeUnit.SECONDS)
            if (status != com.google.mlkit.genai.common.FeatureStatus.AVAILABLE) return null
            val response = futures.generateContent(prompt.take(2500)).get(10, TimeUnit.SECONDS)
            response.candidates.firstOrNull()?.text?.trim()?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }
}
