package uk.pixelinteractor.app.talk

object BriefAim {
    enum class Dest { GROK, YOUTUBE, FREE_AI, WEB, CURATE }

    data class Aim(
        val dest: Dest,
        val query: String,
        val ai: String = "Grok",
        val prompt: String = ""
    )

    private val grokMarks = listOf(
        "research", "investigate", "explore", "super intelligent", "complex",
        "academic", "scholarly", "elite", "cool", "fun", "access technology",
        "history", "music"
    )
    private val hobbyMarks = listOf(
        "hobby", "hobbies", "youtube", "playlist", "watch", "video"
    )
    private val sharpMarks = listOf("quick search", "sharp search", "quick", "sharp")

    fun aim(brief: Watson10.Brief, lastAi: String = "Grok"): Aim {
        val query = brief.query().ifBlank { brief.text() }
        val blob = (brief.intent + " " + brief.text() + " " + query).lowercase()
        val ai = brief.targetAi.ifBlank {
            if (brief.intent == "ask") lastAi.ifBlank { "Grok" } else "Grok"
        }
        if (brief.tidy || brief.intent == "curate" || blob.contains("curate")) {
            return Aim(Dest.CURATE, query, "Grok", "Tidy this question and keep the meaning: $query")
        }
        if (brief.intent == "collect") {
            return Aim(Dest.WEB, query.ifBlank { "links" }, prompt = query)
        }
        if (hobbyMarks.any { blob.contains(it) } && grokMarks.none { brief.intent == it || blob.startsWith(it) }) {
            if (hobbyMarks.any { blob.contains(it) } && !blob.contains("research") && !blob.contains("history")) {
                return Aim(Dest.YOUTUBE, query)
            }
        }
        if (sharpMarks.any { blob.contains(it) }) {
            return Aim(Dest.FREE_AI, query, "Gemini")
        }
        if (brief.intent in setOf("research", "ask") || grokMarks.any { blob.contains(it) } || brief.targetAi.isNotBlank()) {
            val target = brief.targetAi.ifBlank { "Grok" }
            return Aim(Dest.GROK, query, target, promptFor(brief, query))
        }
        if (brief.intent == "search" || brief.dictation.isNotBlank() && brief.commands.isEmpty() && brief.intent.isBlank()) {
            return Aim(Dest.WEB, query)
        }
        if (brief.commands.isEmpty() && brief.dictation.isNotBlank()) {
            return Aim(Dest.WEB, query)
        }
        if (query.isBlank()) return Aim(Dest.WEB, brief.text())
        return Aim(Dest.GROK, query, ai, promptFor(brief, query))
    }

    fun promptFor(brief: Watson10.Brief, query: String): String {
        val intent = brief.intent.ifBlank { "answer" }
        return buildString {
            append("Intent: ")
            append(intent)
            append(". ")
            if (brief.tidy) append("The question was tidied. ")
            append(query.ifBlank { brief.text() })
        }.trim()
    }
}
