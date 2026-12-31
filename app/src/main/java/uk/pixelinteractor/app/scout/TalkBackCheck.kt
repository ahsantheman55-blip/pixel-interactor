package uk.pixelinteractor.app.scout

object TalkBackCheck {
    const val WARNING =
        "TalkBack's voice is reaching the microphone. You may want to turn TalkBack down or use earbuds."

    data class Period(val typicalLevel: Float, val overlaps: Int, val beginnings: Int)

    fun typical(levels: List<Float>): Float {
        if (levels.isEmpty()) return 0f
        val sorted = levels.sorted()
        return sorted[sorted.size / 2]
    }

    fun shouldWarn(
        periods: List<Period>,
        userSpeechLevel: Float,
        headphones: Boolean,
        overlapDetected: Boolean
    ): Boolean {
        if (periods.size < 3) return false
        if (headphones && !overlapDetected) return false
        val loud = periods.count { userSpeechLevel > 0f && it.typicalLevel >= userSpeechLevel }
        val coincident = periods.count { it.overlaps > 0 || it.beginnings > 0 }
        return loud >= 3 || coincident >= 3
    }

    fun splitLevels(samples: List<Pair<Float, Boolean>>): Pair<List<Float>, List<Float>> {
        val talk = samples.filter { it.second }.map { it.first }
        val quiet = samples.filter { !it.second }.map { it.first }
        return talk to quiet
    }
}
