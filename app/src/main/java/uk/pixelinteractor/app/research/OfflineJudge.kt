package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.SavedItem
import uk.pixelinteractor.app.store.ShortItem

/**
 * Local judgment from saved notes and a small starter catalogue.
 * This is not a live copy of the internet, and it can be wrong.
 */
object OfflineJudge {
    data class Seed(val title: String, val summary: String, val url: String, val tags: List<String>)

    private val seeds = listOf(
        Seed("LearnCpp introduction", "A free, text-first C++ tutorial with clear headings. Often easier with a screen reader than video-only courses.", "https://www.learncpp.com/", listOf("c++", "cpp", "programming", "introduction", "accessible")),
        Seed("C++ reference", "Language reference. Dense, but labelled pages and searchable headings.", "https://en.cppreference.com/w/", listOf("c++", "cpp", "reference", "programming")),
        Seed("Wikipedia C++", "A plain overview of the language, history, and uses. Useful first map, not a full course.", "https://en.wikipedia.org/wiki/C%2B%2B", listOf("c++", "cpp", "introduction", "overview")),
        Seed("BBC Bitesize computing", "Short school-level explanations in plain pages. Helpful if you want a gentle start.", "https://www.bbc.co.uk/bitesize/subjects/zvc9q6f", listOf("computing", "introduction", "accessible", "beginner")),
        Seed("Project Gutenberg", "Free public-domain books as plain text or simple HTML. Good for long reading and pinpoint bookmarks.", "https://www.gutenberg.org/", listOf("book", "gutenberg", "reading", "literature", "poem")),
        Seed("Wikipedia", "Encyclopaedia articles with headings. Useful first stop for history, science, and biography.", "https://en.wikipedia.org/wiki/Main_Page", listOf("history", "science", "research", "biography", "encyclopedia")),
        Seed("AppleVis", "Blind-user reports on apps and accessibility. Useful when an app is giving trouble.", "https://www.applevis.com/", listOf("accessibility", "blind", "app", "talkback", "screen reader")),
        Seed("RNIB", "UK sight-loss guidance, technology, and daily living.", "https://www.rnib.org.uk/", listOf("accessibility", "blind", "uk", "rnib")),
        Seed("BBC News", "UK news in relatively structured pages. Ask for a theme, then move with next one.", "https://www.bbc.co.uk/news", listOf("news", "uk", "world", "current")),
        Seed("The Guardian", "News with long articles. Page mapping helps skip junk at the top.", "https://www.theguardian.com/uk", listOf("news", "guardian", "politics", "culture")),
        Seed("IMSLP music library", "Public-domain scores. Useful beside listening, not a player.", "https://imslp.org/", listOf("music", "classical", "composer", "score")),
        Seed("Open Yale courses", "University lectures and notes. Mixed accessibility; start with the text pages.", "https://oyc.yale.edu/", listOf("course", "history", "literature", "study")),
        Seed("Khan Academy", "Lessons with transcripts on many topics. Check each page with TalkBack.", "https://www.khanacademy.org/", listOf("course", "maths", "science", "learn")),
        Seed("Simply Recipes", "Recipe pages with headings. Useful for cooking research.", "https://www.simplyrecipes.com/", listOf("cooking", "recipe", "food")),
        Seed("BBC Good Food", "UK recipes with ingredient lists. Some pages are busy.", "https://www.bbcgoodfood.com/", listOf("cooking", "recipe", "food", "uk")),
        Seed("Poetry Foundation", "Poems and short notes. Useful for literary criticism starts.", "https://www.poetryfoundation.org/", listOf("poem", "poetry", "literature", "criticism")),
        Seed("Stanford Encyclopedia of Philosophy", "Long scholarly articles. Use pinpoint bookmarks.", "https://plato.stanford.edu/", listOf("philosophy", "scholarly", "research")),
        Seed("NHS health pages", "Plain UK health information. Not a diagnosis.", "https://www.nhs.uk/", listOf("health", "nhs", "uk")),
        Seed("YouTube search", "Opens a YouTube search by link. Watson does not press YouTube buttons or read watch history.", "https://www.youtube.com/", listOf("youtube", "video", "documentary", "music", "listen"))
    )

    fun shortlist(criteria: String, saved: List<SavedItem>, limit: Int = 8): List<ShortItem> {
        val words = tokens(criteria)
        val fromSaved = saved.map { item ->
            val score = score(words, item.title + " " + item.notes + " " + item.text.take(400) + " " + item.category)
            ShortItem(
                title = item.title.ifBlank { item.url.ifBlank { "Saved item" } },
                summary = item.notes.ifBlank { item.text.take(140).ifBlank { "Saved earlier in ${item.category}." } },
                url = item.url,
                source = "saved"
            ) to score + 3
        }
        val fromSeeds = seeds.map { seed ->
            val score = score(words, seed.title + " " + seed.summary + " " + seed.tags.joinToString(" "))
            ShortItem(seed.title, seed.summary, seed.url, "starter") to score
        }
        val ranked = (fromSaved + fromSeeds)
            .filter { it.second > 0 || words.isEmpty() }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.title.lowercase() }
        val picked = if (ranked.isEmpty()) fromSeeds.sortedByDescending { score(words, it.first.title) }.map { it.first } else ranked
        val size = when {
            picked.size <= 5 -> picked.size.coerceAtLeast(1)
            else -> picked.size.coerceAtMost(limit.coerceIn(5, 10))
        }
        return picked.take(size.coerceAtLeast(1).coerceAtMost(10))
    }

    fun opinion(criteria: String): String {
        val words = tokens(criteria)
        val topic = words.take(6).joinToString(" ").ifBlank { "this request" }
        return "Before searching, I would start with saved notes on $topic, then a plain text source with headings, then a YouTube search by link if you want listening. I judge accessibility by headings, named controls, and readable text. Really good is a judgment, not a fact I can prove without reading the page."
    }

    fun pertinence(circumstance: String, notes: List<String>): List<String> {
        val words = tokens(circumstance)
        return notes.sortedByDescending { score(words, it) }.take(7)
    }

    fun tokens(text: String): List<String> {
        return text.lowercase()
            .replace(Regex("[^a-z0-9+ ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length > 2 && it !in stop }
    }

    private fun score(words: List<String>, hay: String): Int {
        if (words.isEmpty()) return 1
        val text = hay.lowercase()
        val hits = words.count { text.contains(it) }
        return hits * 3
    }

    private val stop = setOf(
        "the", "and", "for", "with", "that", "this", "from", "have", "what", "your",
        "find", "really", "good", "please", "want", "about", "into", "some"
    )
}
