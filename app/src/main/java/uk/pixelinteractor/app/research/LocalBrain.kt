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
        val nano = tryNanoDetailed(
            "Write a short spoken research brief for a blind British user about $topic. " +
                "Sources: ${items.take(8).joinToString { it.title }}. Pages: ${pages.take(2).joinToString(" ").take(1200)}"
        )
        lastEngine = if (nano.usedNano) "gemini-nano" else "extractive"
        return if (!nano.text.isNullOrBlank()) "$structured ${nano.text}" else "$structured ${plainNote(nano.reason)}"
    }

    fun answer(question: String, brief: String, pages: List<String>): String {
        val nano = tryNanoDetailed(
            "Answer briefly for a blind British user. Question: $question. Brief: $brief. Pages: ${pages.joinToString(" ").take(1800)}"
        )
        lastEngine = if (nano.usedNano) "gemini-nano" else "extractive"
        val local = ResearchBrief.answer(question, brief, pages)
        return if (!nano.text.isNullOrBlank()) nano.text else "$local ${plainNote(nano.reason)}"
    }

    fun plainNote(reason: String): String {
        return when (reason) {
            "DOWNLOADABLE", "DOWNLOADING" -> "Gemini Nano is still downloading, so I used the collected notes."
            "UNAVAILABLE" -> "Gemini Nano is unavailable, so I used the collected notes."
            "TIMEOUT" -> "Gemini Nano timed out, so I used the collected notes."
            "BUSY" -> "Gemini Nano was busy, so I used the collected notes."
            "BACKGROUND_USE_BLOCKED" -> "Gemini Nano can think only while Watson is in front, so I used the collected notes."
            "PER_APP_BATTERY_USE_QUOTA_EXCEEDED" -> "Gemini Nano reached its quota, so I used the collected notes."
            else -> "Gemini Nano was not used, so I used the collected notes."
        }
    }

    fun summariseOne(site: String, reply: String, foreground: Boolean): NanoFallback.Outcome {
        if (!foreground) {
            lastEngine = "extractive"
            return NanoFallback.Outcome(NanoFallback.localSummary(site, reply), "BACKGROUND_USE_BLOCKED", false)
        }
        val latest = if (reply.length > 3000) reply.takeLast(3000) else reply
        val nano = tryNanoDetailed("Summarise this one AI reply into a short spoken takeaway for a blind British user. Site: $site. Reply: $latest")
        return if (!nano.text.isNullOrBlank()) {
            lastEngine = "gemini-nano"
            NanoFallback.Outcome(nano.text, "ok", true)
        } else {
            lastEngine = "extractive"
            NanoFallback.Outcome(NanoFallback.localSummary(site, latest), nano.reason, false)
        }
    }

    fun compareSummaries(summaries: Map<String, String>, foreground: Boolean): NanoFallback.Outcome {
        val compact = summaries.entries.joinToString(" ") { "${it.key}: ${it.value.take(400)}" }
        if (!foreground) {
            lastEngine = "extractive"
            return NanoFallback.Outcome(NanoFallback.localCompare(summaries), "BACKGROUND_USE_BLOCKED", false)
        }
        val nano = tryNanoDetailed("Compare these short AI takeaways. Note agreements, differences, and unique points. $compact")
        return if (!nano.text.isNullOrBlank()) {
            lastEngine = "gemini-nano"
            NanoFallback.Outcome(nano.text, "ok", true)
        } else {
            lastEngine = "extractive"
            NanoFallback.Outcome(NanoFallback.localCompare(summaries), nano.reason, false)
        }
    }

    fun shapePrompt(topic: String, answers: List<String>, foreground: Boolean): NanoFallback.Outcome {
        val local = "Please answer clearly for a blind British user. Topic: $topic. ${answers.joinToString(" ")}".trim()
        if (!foreground) return NanoFallback.Outcome(local, "BACKGROUND_USE_BLOCKED", false)
        val nano = tryNanoDetailed("Turn this into one clear question for other AI sites. Topic: $topic. Details: ${answers.joinToString(" ")}")
        return if (!nano.text.isNullOrBlank()) NanoFallback.Outcome(nano.text, "ok", true)
        else NanoFallback.Outcome(local, nano.reason, false)
    }

    private fun tryNano(prompt: String): String? = tryNanoDetailed(prompt).text

    private fun tryNanoDetailed(prompt: String): NanoFallback.Outcome {
        return try {
            val model = com.google.mlkit.genai.prompt.Generation.getClient()
            val futures = com.google.mlkit.genai.prompt.java.GenerativeModelFutures.from(model)
            val status = futures.checkStatus().get(3, TimeUnit.SECONDS)
            if (status != com.google.mlkit.genai.common.FeatureStatus.AVAILABLE) {
                val reason = when (status) {
                    com.google.mlkit.genai.common.FeatureStatus.DOWNLOADABLE -> "DOWNLOADABLE"
                    com.google.mlkit.genai.common.FeatureStatus.DOWNLOADING -> "DOWNLOADING"
                    else -> "UNAVAILABLE"
                }
                return NanoFallback.Outcome(null, reason, false)
            }
            val response = futures.generateContent(prompt.take(2500)).get(10, TimeUnit.SECONDS)
            val text = response.candidates.firstOrNull()?.text?.trim()?.takeIf { it.isNotBlank() }
            NanoFallback.Outcome(text, if (text == null) "UNAVAILABLE" else "ok", text != null)
        } catch (error: Throwable) {
            val reason = NanoFallback.classify(error)
            if (reason == "BUSY") {
                try {
                    Thread.sleep(800)
                    val model = com.google.mlkit.genai.prompt.Generation.getClient()
                    val futures = com.google.mlkit.genai.prompt.java.GenerativeModelFutures.from(model)
                    val response = futures.generateContent(prompt.take(1800)).get(8, TimeUnit.SECONDS)
                    val text = response.candidates.firstOrNull()?.text?.trim()?.takeIf { it.isNotBlank() }
                    if (!text.isNullOrBlank()) return NanoFallback.Outcome(text, "ok", true)
                } catch (_: Throwable) {
                }
            }
            val timedOut = error is java.util.concurrent.TimeoutException || error.cause is java.util.concurrent.TimeoutException
            NanoFallback.Outcome(null, if (timedOut) "TIMEOUT" else reason, false)
        }
    }
}
