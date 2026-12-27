package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.ShortItem
import uk.pixelinteractor.app.store.SiteFeedback

object ResearchAdvisor {
    data class Advice(
        val spoken: String,
        val ranked: List<SourceGrader.Graded>,
        val firstUrl: String,
        val firstTitle: String
    )

    fun advise(topic: String, findings: List<ShortItem>, feedback: List<SiteFeedback>): Advice {
        val ranked = SourceGrader.rank(findings, topic, feedback)
        val scholarly = ranked.filter { !it.item.url.contains("youtube") }.take(3)
        val films = ranked.filter { it.item.url.contains("youtube") || it.item.source == "youtube" }.take(2)
        val first = ranked.firstOrNull()
        val bits = mutableListOf<String>()
        bits += "I went looking for $topic and compared the sources I could reach."
        bits += SourceDirectories.spokenChoice(topic)
        bits += SourceGrader.spokenTop(ranked)
        bits += "For deep research I suggest this path."
        if (scholarly.isNotEmpty()) {
            bits += "Start with a scholarly or plain web source: ${scholarly.joinToString("; ") { "${it.item.title}, grade ${it.grade}" }}."
        }
        if (films.isNotEmpty()) {
            bits += "Then use YouTube for listening, graded as entertainment unless it is a serious documentary: ${films.joinToString("; ") { "${it.item.title}, grade ${it.grade}" }}."
        }
        bits += "Compare at least two sources before treating one page as the answer. Keep notes as you go. I will not open a page until you say yes, open it, or continue."
        if (first != null) {
            bits += "The first source I would open is ${first.item.title}, grade ${first.grade}. Say yes to open it, or name a different choice."
        } else {
            bits += "I could not reach a first source. Say the topic again when a network is present."
        }
        return Advice(
            spoken = bits.joinToString(" "),
            ranked = ranked,
            firstUrl = first?.item?.url.orEmpty(),
            firstTitle = first?.item?.title.orEmpty()
        )
    }
}
