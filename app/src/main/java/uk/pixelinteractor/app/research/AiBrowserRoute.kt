package uk.pixelinteractor.app.research

object AiBrowserRoute {
    enum class Mode { EMBEDDED, CHROME }

    fun modeFor(site: AiShortlist.Site, forceChrome: Boolean = false, blocked: Boolean = false): Mode {
        if (forceChrome || blocked) return Mode.CHROME
        val hay = "${site.name} ${site.url}".lowercase()
        if (hay.contains("gemini.google.com") || hay.contains("youtube.com") || hay.contains("youtu.be") || site.name.equals("Gemini", true)) {
            return Mode.CHROME
        }
        return Mode.EMBEDDED
    }

    fun looksBlocked(text: String): Boolean {
        val value = text.lowercase()
        return value.contains("disallowed_useragent") ||
            value.contains("couldn't sign you in") ||
            value.contains("couldn’t sign you in") ||
            value.contains("this browser or app may not be secure") ||
            value.contains("verify you are human") ||
            value.contains("just a moment") ||
            value.contains("checking your browser") ||
            value.contains("challenges.cloudflare.com") ||
            value.contains("accounts.google.com/v3/signin") ||
            value.contains("accounts.google.com/o/oauth2") ||
            value.contains("oauth") && value.contains("blocked")
    }
}
