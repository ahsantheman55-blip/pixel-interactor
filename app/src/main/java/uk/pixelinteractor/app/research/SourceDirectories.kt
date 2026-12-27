package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.store.ShortItem

/**
 * Starting websites checked as real public addresses.
 * These are directories and well-known homes, not invented pages.
 */
object SourceDirectories {
    data class Entry(val title: String, val url: String, val subject: String, val kind: String, val note: String)

    val academic = listOf(
        Entry("Google Scholar", "https://scholar.google.com/", "all subjects", "academic", "Search scholarly articles across subjects."),
        Entry("Semantic Scholar", "https://www.semanticscholar.org/", "all subjects", "academic", "Academic paper search with plain result pages."),
        Entry("JSTOR", "https://www.jstor.org/", "humanities", "academic", "Journal archive. Some articles need a library login."),
        Entry("PubMed", "https://pubmed.ncbi.nlm.nih.gov/", "medicine", "academic", "Medical and life-science papers."),
        Entry("NCBI Bookshelf", "https://www.ncbi.nlm.nih.gov/books/", "medicine", "academic", "Free biomedical books and reports."),
        Entry("arXiv", "https://arxiv.org/", "science", "academic", "Open science preprints, often with HTML or PDF."),
        Entry("CORE", "https://core.ac.uk/", "all subjects", "academic", "Open-access research papers."),
        Entry("BASE", "https://www.base-search.net/", "all subjects", "academic", "Academic search engine from Bielefeld."),
        Entry("WorldCat", "https://search.worldcat.org/", "all subjects", "academic", "Library catalogue search."),
        Entry("Stanford Encyclopedia of Philosophy", "https://plato.stanford.edu/", "philosophy", "academic", "Long scholarly articles with headings."),
        Entry("Perseus Digital Library", "https://www.perseus.tufts.edu/hopper/", "classics", "academic", "Greek and Latin texts and tools."),
        Entry("Library of Congress", "https://www.loc.gov/", "history", "academic", "US national library collections."),
        Entry("British Library", "https://www.bl.uk/", "history", "academic", "UK national library."),
        Entry("The National Archives", "https://www.nationalarchives.gov.uk/", "history", "academic", "UK government and historical records."),
        Entry("University of Cambridge", "https://www.cam.ac.uk/", "all subjects", "academic", "University starting point."),
        Entry("Open Yale Courses", "https://oyc.yale.edu/", "all subjects", "academic", "University lectures and notes."),
        Entry("Khan Academy", "https://www.khanacademy.org/", "all subjects", "academic", "Lessons, many with transcripts."),
        Entry("BBC Bitesize", "https://www.bbc.co.uk/bitesize", "school", "academic", "Short school-level explanations."),
        Entry("NASA", "https://www.nasa.gov/", "science", "academic", "Space and science pages."),
        Entry("Encyclopaedia Britannica", "https://www.britannica.com/", "all subjects", "academic", "Reference articles."),
        Entry("Wikipedia", "https://en.wikipedia.org/wiki/Main_Page", "all subjects", "academic", "First map of a subject, with headings."),
        Entry("DOAJ", "https://www.doaj.org/", "all subjects", "academic", "Directory of open-access journals."),
        Entry("Europe PMC", "https://europepmc.org/", "medicine", "academic", "Life-science literature."),
        Entry("Oxford University", "https://www.ox.ac.uk/", "all subjects", "academic", "University starting point."),
        Entry("Europeana", "https://www.europeana.eu/en", "culture", "academic", "European cultural heritage collections."),
        Entry("World History Encyclopedia", "https://www.worldhistory.org/", "history", "academic", "History articles with headings."),
        Entry("British Museum", "https://www.britishmuseum.org/", "history", "academic", "Museum collection starting point."),
        Entry("Smithsonian", "https://www.si.edu/", "science", "academic", "Museum and research starting point."),
        Entry("The Met", "https://www.metmuseum.org/", "art", "academic", "Museum collection starting point.")
    )

    val youtubeDocumentary = listOf(
        Entry("TED", "https://www.youtube.com/@TED", "talks", "youtube", "Talks channel. Open by link only."),
        Entry("CrashCourse", "https://www.youtube.com/@CrashCourse", "education", "youtube", "Subject courses by link."),
        Entry("OpenLearn from The Open University", "https://www.youtube.com/@OpenLearn_OU", "education", "youtube", "Open University films."),
        Entry("The Royal Institution", "https://www.youtube.com/@TheRoyalInstitution", "science", "youtube", "Science talks."),
        Entry("DW Documentary", "https://www.youtube.com/@DWDocumentary", "documentary", "youtube", "Documentary channel."),
        Entry("PBS", "https://www.youtube.com/@PBS", "documentary", "youtube", "Public broadcasting films."),
        Entry("BBC", "https://www.youtube.com/@BBC", "documentary", "youtube", "BBC channel."),
        Entry("BBC Earth", "https://www.youtube.com/@BBCEarth", "nature", "youtube", "Nature documentaries."),
        Entry("Nat Geo", "https://www.youtube.com/@NatGeo", "documentary", "youtube", "National Geographic channel."),
        Entry("Smithsonian Channel", "https://www.youtube.com/@SmithsonianChannel", "documentary", "youtube", "History and science films."),
        Entry("HISTORY", "https://www.youtube.com/@history", "history", "youtube", "History channel."),
        Entry("Khan Academy YouTube", "https://www.youtube.com/@khanacademy", "education", "youtube", "Lesson videos by link.")
    )

    val internet = listOf(
        Entry("WWW Virtual Library", "https://vlib.org/", "all subjects", "directory", "Long-running subject directory."),
        Entry("RefSeek", "https://www.refseek.com/", "all subjects", "directory", "Academic and reference search."),
        Entry("Internet Archive", "https://archive.org/", "all subjects", "directory", "Books, audio, and archived pages."),
        Entry("Standard Ebooks", "https://standardebooks.org/ebooks", "literature", "directory", "Carefully produced public-domain books.")
    )

    val gutenberg = listOf(
        Entry("Project Gutenberg", "https://www.gutenberg.org/", "books", "gutenberg", "Public-domain books."),
        Entry("Project Gutenberg bookshelves", "https://www.gutenberg.org/ebooks/bookshelf/", "books", "gutenberg", "Category shelves."),
        Entry("Project Gutenberg categories", "https://www.gutenberg.org/ebooks/categories", "books", "gutenberg", "Category index."),
        Entry("Gutenberg Harvard Classics", "https://www.gutenberg.org/ebooks/bookshelf/40", "literature", "gutenberg", "Harvard Classics shelf."),
        Entry("Gutenberg Science Fiction", "https://www.gutenberg.org/ebooks/bookshelf/68", "fiction", "gutenberg", "Science fiction shelf."),
        Entry("Gutenberg Folklore", "https://www.gutenberg.org/ebooks/bookshelf/37", "folklore", "gutenberg", "Folklore shelf."),
        Entry("Gutenberg African American Writers", "https://www.gutenberg.org/ebooks/bookshelf/6", "literature", "gutenberg", "African American writers shelf."),
        Entry("Gutenberg Architecture", "https://www.gutenberg.org/ebooks/bookshelf/10", "architecture", "gutenberg", "Architecture shelf.")
    )

    val blindOrganisations = listOf(
        Entry("RNIB", "https://www.rnib.org.uk/", "sight loss", "blind", "UK sight-loss charity."),
        Entry("RNIB living with sight loss", "https://www.rnib.org.uk/living-with-sight-loss/", "sight loss", "blind", "Daily living guidance."),
        Entry("American Foundation for the Blind", "https://www.afb.org/", "sight loss", "blind", "US blindness organisation."),
        Entry("AFB blindness and low vision", "https://www.afb.org/blindness-and-low-vision", "sight loss", "blind", "Blindness information."),
        Entry("Guide Dogs UK", "https://www.guidedogs.org.uk/", "sight loss", "blind", "UK guide dog charity."),
        Entry("AppleVis", "https://www.applevis.com/", "accessibility", "blind", "Blind-user reports on apps."),
        Entry("Perkins School for the Blind", "https://www.perkins.org/", "sight loss", "blind", "Education and resources."),
        Entry("Macular Society", "https://www.macularsociety.org/", "sight loss", "blind", "UK macular disease charity."),
        Entry("Sightsavers", "https://www.sightsavers.org/", "sight loss", "blind", "International sight charity."),
        Entry("Blind Veterans UK", "https://www.blindveterans.org.uk/", "sight loss", "blind", "Support for blind veterans."),
        Entry("Vision Australia", "https://www.visionaustralia.org/", "sight loss", "blind", "Australian blindness organisation."),
        Entry("CNIB", "https://www.cnib.ca/en", "sight loss", "blind", "Canadian blindness organisation."),
        Entry("National Federation of the Blind", "https://www.nfb.org/", "sight loss", "blind", "US blindness organisation.")
    )

    fun all(): List<Entry> = academic + youtubeDocumentary + internet + gutenberg + blindOrganisations

    fun matching(topic: String, limit: Int = 12): List<ShortItem> {
        val words = OfflineJudge.tokens(topic)
        return all().map { entry ->
            val hay = "${entry.title} ${entry.subject} ${entry.note} ${entry.kind}"
            val score = if (words.isEmpty()) 1 else words.count { hay.lowercase().contains(it) }
            entry to score
        }.sortedByDescending { it.second }
            .filter { it.second > 0 || words.isEmpty() }
            .take(limit)
            .map { ShortItem(it.first.title, it.first.note, it.first.url, it.first.kind) }
            .ifEmpty { academic.take(4).map { ShortItem(it.title, it.note, it.url, it.kind) } }
    }

    fun spokenChoice(topic: String): String {
        val picks = matching(topic, 4)
        return "For $topic I would start from these directories: ${picks.joinToString("; ") { it.title }}."
    }
}
