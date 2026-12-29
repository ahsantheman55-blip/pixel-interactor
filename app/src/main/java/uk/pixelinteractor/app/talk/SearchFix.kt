package uk.pixelinteractor.app.talk

object SearchFix {
    data class Diagnosis(
        val kind: String,
        val spoken: String,
        val retryQuery: String = ""
    )

    fun cleanQuery(raw: String): String {
        return raw.replace(Regex("""[^\p{L}\p{N}\s"':+\-]"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun diagnose(pageText: String, query: String, searchBox: String = ""): Diagnosis {
        val hay = "$pageText $searchBox".lowercase()
        if (listOf("captcha", "unusual traffic", "are you a robot", "verify you are human", "recaptcha").any { hay.contains(it) }) {
            return Diagnosis("captcha", "This is a captcha. I will not try to solve it.")
        }
        if (listOf("before you continue", "accept all", "i agree", "consent", "cookie").any { hay.contains(it) } &&
            listOf("accept all", "i agree", "consent", "allow all", "i understand", "agree").any { hay.contains(it) }
        ) {
            return Diagnosis("consent", "A cookie consent banner is in the way.")
        }
        val cleaned = cleanQuery(query)
        val box = cleanQuery(searchBox)
        if (cleaned.isNotBlank() && cleaned != query.trim()) {
            return Diagnosis("garbled", "The query had stray symbols. I will retry with $cleaned.", cleaned)
        }
        if (box.isNotBlank() && cleaned.isNotBlank() && box != cleaned && !box.contains(cleaned.take(12).lowercase())) {
            return Diagnosis("garbled", "The search box does not match what I asked. I will retry with $cleaned.", cleaned)
        }
        return Diagnosis("empty", "The search came back empty.")
    }

    fun consentLabel(label: String): Boolean {
        val lower = label.lowercase().trim()
        return listOf("accept all", "i agree", "agree", "consent", "allow all", "allow", "i understand").any {
            lower == it || lower.startsWith("$it ")
        }
    }
}
