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

    private val lock = Any()
    @Volatile private var model: com.google.mlkit.genai.prompt.GenerativeModel? = null
    @Volatile private var futures: com.google.mlkit.genai.prompt.java.GenerativeModelFutures? = null
    @Volatile private var lastStatus: Int = com.google.mlkit.genai.common.FeatureStatus.UNAVAILABLE
    @Volatile private var lastError: String = ""
    @Volatile private var downloadInProgress: Boolean = false
    @Volatile private var downloadStarted: Boolean = false
    @Volatile private var bytesDownloaded: Long = 0
    @Volatile private var bytesToDownload: Long = 0
    @Volatile private var warmed: Boolean = false
    @Volatile private var readyThreadStarted: Boolean = false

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

    fun converse(
        userText: String,
        history: List<Pair<String, String>>,
        contextSummary: String,
        foreground: Boolean
    ): NanoFallback.Outcome {
        if (!foreground) {
            lastEngine = "extractive"
            return NanoFallback.Outcome(
                "I can think with Gemini Nano only while Watson is in front.",
                "BACKGROUND_USE_BLOCKED",
                false
            )
        }
        val prompt = ConversationRoute.buildPrompt(userText, history, contextSummary)
        val nano = tryNanoDetailed(prompt)
        return if (!nano.text.isNullOrBlank()) {
            lastEngine = "gemini-nano"
            val action = NanoActions.parse(nano.text)
            val spokenSource = action?.spoken?.ifBlank { nano.text } ?: nano.text
            val spoken = ConversationRoute.spokenReply(spokenSource, userText)
            val packed = if (action != null) "[ACTION:${action.action}${if (action.argument.isBlank()) "" else ":${action.argument}"}] $spoken" else spoken
            NanoFallback.Outcome(packed, "ok", true)
        } else {
            lastEngine = "extractive"
            NanoFallback.Outcome(
                "I could not get a Gemini Nano reply. ${statusReport()}",
                nano.reason,
                false
            )
        }
    }

    fun plainNote(reason: String): String {
        return when (reason) {
            "DOWNLOADABLE" -> "Gemini Nano still needs downloading, so I used the collected notes."
            "DOWNLOADING" -> if (downloadInProgress) {
                "Gemini Nano is downloading, so I used the collected notes."
            } else {
                "Gemini Nano is not ready yet, so I used the collected notes."
            }
            "UNAVAILABLE" -> "Gemini Nano is unavailable, so I used the collected notes."
            "TIMEOUT" -> "Gemini Nano timed out, so I used the collected notes."
            "BUSY" -> "Gemini Nano was busy, so I used the collected notes."
            "BACKGROUND_USE_BLOCKED" -> "Gemini Nano can think only while Watson is in front, so I used the collected notes."
            "PER_APP_BATTERY_USE_QUOTA_EXCEEDED" -> "Gemini Nano reached its quota, so I used the collected notes."
            else -> "Gemini Nano was not used, so I used the collected notes."
        }
    }

    fun statusText(
        status: Int,
        downloading: Boolean,
        downloaded: Long,
        total: Long,
        error: String
    ): String {
        return when (status) {
            com.google.mlkit.genai.common.FeatureStatus.AVAILABLE ->
                "Gemini Nano is available."
            com.google.mlkit.genai.common.FeatureStatus.DOWNLOADING -> {
                val progress = if (total > 0) " ${((downloaded * 100) / total).coerceIn(0, 100)} percent." else ""
                "Gemini Nano is downloading.$progress"
            }
            com.google.mlkit.genai.common.FeatureStatus.DOWNLOADABLE ->
                if (downloading) "Gemini Nano download has started."
                else "Gemini Nano is downloadable. I am starting the download."
            else -> {
                val detail = error.ifBlank { "AICore did not report a usable model." }
                "Gemini Nano is unavailable. $detail"
            }
        }
    }

    fun statusReport(): String {
        return try {
            val status = client().checkStatus().get(5, TimeUnit.SECONDS)
            lastStatus = status
            if (status == com.google.mlkit.genai.common.FeatureStatus.DOWNLOADABLE) {
                startDownload()
            }
            if (status == com.google.mlkit.genai.common.FeatureStatus.AVAILABLE) {
                warmupIfNeeded()
            }
            statusText(status, downloadInProgress, bytesDownloaded, bytesToDownload, lastError)
        } catch (error: Throwable) {
            lastError = error.message ?: error.javaClass.simpleName
            lastStatus = com.google.mlkit.genai.common.FeatureStatus.UNAVAILABLE
            statusText(lastStatus, downloadInProgress, bytesDownloaded, bytesToDownload, lastError)
        }
    }

    fun ensureReadyAsync() {
        if (readyThreadStarted && (downloadInProgress || lastStatus == com.google.mlkit.genai.common.FeatureStatus.AVAILABLE)) {
            return
        }
        readyThreadStarted = true
        Thread {
            try {
                val status = client().checkStatus().get(5, TimeUnit.SECONDS)
                lastStatus = status
                when (status) {
                    com.google.mlkit.genai.common.FeatureStatus.DOWNLOADABLE -> startDownload()
                    com.google.mlkit.genai.common.FeatureStatus.DOWNLOADING -> downloadInProgress = true
                    com.google.mlkit.genai.common.FeatureStatus.AVAILABLE -> warmupIfNeeded()
                    else -> lastError = lastError.ifBlank { "Feature status unavailable." }
                }
            } catch (error: Throwable) {
                lastError = error.message ?: error.javaClass.simpleName
                lastStatus = com.google.mlkit.genai.common.FeatureStatus.UNAVAILABLE
            }
        }.start()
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

    private fun client(): com.google.mlkit.genai.prompt.java.GenerativeModelFutures {
        synchronized(lock) {
            val existing = futures
            if (existing != null) return existing
            val created = com.google.mlkit.genai.prompt.Generation.getClient()
            model = created
            val wrapped = com.google.mlkit.genai.prompt.java.GenerativeModelFutures.from(created)
            futures = wrapped
            return wrapped
        }
    }

    private fun startDownload() {
        synchronized(lock) {
            if (downloadInProgress) return
            downloadInProgress = true
            downloadStarted = true
        }
        try {
            client().download(object : com.google.mlkit.genai.common.DownloadCallback {
                override fun onDownloadStarted(bytesToDownload: Long) {
                    this@LocalBrain.bytesToDownload = bytesToDownload
                    downloadInProgress = true
                    lastStatus = com.google.mlkit.genai.common.FeatureStatus.DOWNLOADING
                }

                override fun onDownloadProgress(totalBytesDownloaded: Long) {
                    bytesDownloaded = totalBytesDownloaded
                    downloadInProgress = true
                }

                override fun onDownloadCompleted() {
                    downloadInProgress = false
                    lastStatus = com.google.mlkit.genai.common.FeatureStatus.AVAILABLE
                    lastError = ""
                    warmupIfNeeded()
                }

                override fun onDownloadFailed(e: com.google.mlkit.genai.common.GenAiException) {
                    downloadInProgress = false
                    lastError = e.message ?: "Download failed with code ${e.errorCode}."
                    lastStatus = com.google.mlkit.genai.common.FeatureStatus.UNAVAILABLE
                }
            })
        } catch (error: Throwable) {
            downloadInProgress = false
            lastError = error.message ?: error.javaClass.simpleName
        }
    }

    private fun warmupIfNeeded() {
        if (warmed) return
        try {
            client().warmup().get(15, TimeUnit.SECONDS)
            warmed = true
        } catch (error: Throwable) {
            lastError = error.message ?: error.javaClass.simpleName
        }
    }

    private fun tryNanoDetailed(prompt: String): NanoFallback.Outcome {
        return try {
            val status = client().checkStatus().get(5, TimeUnit.SECONDS)
            lastStatus = status
            if (status != com.google.mlkit.genai.common.FeatureStatus.AVAILABLE) {
                val reason = when (status) {
                    com.google.mlkit.genai.common.FeatureStatus.DOWNLOADABLE -> {
                        startDownload()
                        "DOWNLOADABLE"
                    }
                    com.google.mlkit.genai.common.FeatureStatus.DOWNLOADING -> {
                        downloadInProgress = true
                        "DOWNLOADING"
                    }
                    else -> "UNAVAILABLE"
                }
                return NanoFallback.Outcome(null, reason, false)
            }
            warmupIfNeeded()
            val response = client().generateContent(prompt.take(2500)).get(25, TimeUnit.SECONDS)
            val text = response.candidates.firstOrNull()?.text?.trim()?.takeIf { it.isNotBlank() }
            NanoFallback.Outcome(text, if (text == null) "UNAVAILABLE" else "ok", text != null)
        } catch (error: Throwable) {
            lastError = error.message ?: error.javaClass.simpleName
            val reason = NanoFallback.classify(error)
            if (reason == "BUSY") {
                try {
                    Thread.sleep(800)
                    val response = client().generateContent(prompt.take(1800)).get(15, TimeUnit.SECONDS)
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
