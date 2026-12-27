package uk.pixelinteractor.app.nav

object PhoneAdvisor {
    fun advise(action: String, screenSummary: String, options: List<String>): String {
        val bits = mutableListOf<String>()
        bits += "I looked around before acting."
        if (screenSummary.isNotBlank()) bits += screenSummary
        if (options.isNotEmpty()) {
            bits += "I compared these options: ${options.take(6).joinToString("; ")}."
        } else {
            bits += "I could not see named options on this screen."
        }
        bits += "My advice is to $action. I will wait. Say yes to go ahead, or no to stay here. I will not switch TalkBack off."
        return bits.joinToString(" ")
    }
}
