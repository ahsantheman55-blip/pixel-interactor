package uk.pixelinteractor.app.talk

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DayResearch(private val dir: File) {
    private val day: String = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date())
    private val log = File(dir, "watson_day_$day.txt")
    private val gathered = File(dir, "watson_today.txt")
    private val pagesDir = File(dir, "watson_pages_$day")

    fun add(kind: String, topic: String, body: String, url: String = ""): File? {
        dir.mkdirs()
        val stamp = SimpleDateFormat("HH:mm", Locale.UK).format(Date())
        val stored = if (kind == "page" || kind == "section") saveBody(kind, topic, body, url) else null
        val payload = stored?.name ?: body.replace("\n", " ").trim()
        log.appendText("[$stamp]\t$kind\t${topic.ifBlank { "general" }}\t$payload\t$url\n")
        return stored
    }

    fun saveBody(kind: String, topic: String, body: String, url: String): File {
        pagesDir.mkdirs()
        val safe = topic.ifBlank { "page" }.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "page" }
        val file = File(pagesDir, "${safe}_${System.currentTimeMillis()}.txt")
        file.writeText(buildString {
            appendLine(topic.ifBlank { "Saved $kind" })
            appendLine("Source: $url")
            appendLine()
            append(body.trim())
            appendLine()
        })
        return file
    }

    fun gather(notes: TalkNotes): File {
        dir.mkdirs()
        val groups = linkedMapOf<String, MutableList<String>>()
        var questions = 0
        var notesCount = 0
        var pages = 0
        if (log.exists()) {
            log.readLines().filter { it.isNotBlank() }.forEach { line ->
                val parts = line.split('\t')
                val kind = parts.getOrNull(1).orEmpty()
                val topic = parts.getOrNull(2)?.ifBlank { "general" } ?: "general"
                val payload = parts.getOrNull(3).orEmpty()
                val url = parts.getOrNull(4).orEmpty()
                val block = when (kind) {
                    "page", "section" -> {
                        pages += 1
                        val file = File(pagesDir, payload)
                        val text = if (file.exists()) file.readText() else payload
                        "$kind\n$text\nSource: $url"
                    }
                    "note" -> {
                        notesCount += 1
                        "note: $payload\nSource: $url"
                    }
                    else -> {
                        questions += 1
                        "question: $payload"
                    }
                }
                groups.getOrPut(topic) { mutableListOf() }.add(block)
            }
        }
        val loggedNotes = groups.values.flatten().filter { it.startsWith("note:") }.toSet()
        notes.all().forEach { note ->
            val block = "note: ${note.body}\nSource: ${note.url}"
            if (block in loggedNotes || groups.values.flatten().any { it.contains(note.body) && it.startsWith("note:") }) return@forEach
            notesCount += 1
            groups.getOrPut(note.title.ifBlank { "saved" }) { mutableListOf() }.add(block)
        }
        val text = buildString {
            appendLine("Watson research for $day")
            appendLine()
            if (groups.isEmpty()) appendLine("Nothing has been saved today.")
            groups.forEach { (topic, lines) ->
                appendLine("## $topic")
                lines.forEach { appendLine(it); appendLine() }
            }
        }
        gathered.writeText(text)
        lastCounts = Triple(questions, notesCount, pages)
        lastSubjects = groups.keys.toList()
        return gathered
    }

    var lastCounts: Triple<Int, Int, Int> = Triple(0, 0, 0)
        private set
    var lastSubjects: List<String> = emptyList()
        private set

    fun spokenSummary(file: File): String {
        if (!file.exists()) return "There is no research document for today yet."
        gatherIfNeeded()
        val (questions, notes, pages) = lastCounts
        val subjectBit = if (lastSubjects.isEmpty()) "no subjects yet" else lastSubjects.joinToString(", ")
        return "Today's research has $questions questions, $notes notes, and $pages saved pages, grouped as $subjectBit."
    }

    fun todayFile(): File = gathered

    fun pageFiles(): List<File> = pagesDir.listFiles()?.toList().orEmpty()

    private fun gatherIfNeeded() {
        if (!gathered.exists()) gather(TalkNotes(File(dir, "watson_notes_unused.txt")))
    }
}
