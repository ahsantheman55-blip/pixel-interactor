package uk.pixelinteractor.app.trouble

object KnownIssues {
    fun localAdvice(appName: String, labels: List<String>): String {
        val name = appName.lowercase()
        val joined = labels.joinToString(" ").lowercase()
        val bits = mutableListOf<String>()
        when {
            name.contains("youtube") -> bits += "YouTube often has crowded controls. I can open searches, videos, and playlists by link. I do not press YouTube buttons, and I cannot read watch history."
            name.contains("chrome") || name.contains("browser") -> bits += "In a browser, start with map the page or jump to content. Long articles can use 5 percent jumps and pinpoint bookmarks."
            name.contains("bank") || joined.contains("password") -> bits += "Banking and password screens may block screenshots. I never fill passwords."
            labels.count { it.isBlank() } > 3 || labels.any { it.length < 2 } -> bits += "Some controls look unlabelled. I can guess from nearby text, and the guess can be wrong."
            name.contains("game") || name.contains("chess") -> bits += "Games often hide labels. I can list what the screen exposes. I am not a full chess engine in this version."
            else -> bits += "I will use the labels on screen, a screenshot if Android allows it, and any saved notes about this app."
        }
        if (joined.contains("advert") || joined.contains("cookie") || joined.contains("subscribe")) {
            bits += "There may be adverts or a cookie notice. Jump to content can skip some of that."
        }
        return bits.joinToString(" ")
    }

    fun tooHard(labels: List<String>, ocr: String, screenshotOk: Boolean): Boolean {
        val useful = labels.count { it.length > 2 }
        return useful < 2 && ocr.length < 12 && !screenshotOk
    }
}
