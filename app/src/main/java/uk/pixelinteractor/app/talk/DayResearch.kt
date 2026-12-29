package uk.pixelinteractor.app.talk

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DayResearch(private val dir: File) {
    private val day: String = SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(Date())
    private val log = File(dir, "watson_day_$day.txt")
    private val gathered = File(dir, "watson_today.txt")

    fun add(kind: String, topic: String, body: String, url: String = "") {
        dir.mkdirs()
        val stamp = SimpleDateFormat("HH:mm", Locale.UK).format(Date())
        log.appendText("[$stamp] $kind | ${topic.ifBlank { "general" }} | $body | $url\n")
    }

    fun gather(notes: TalkNotes): File {
        dir.mkdirs()
        val groups = linkedMapOf<String, MutableList<String>>()
        if (log.exists()) {
            log.readLines().forEach { line ->
                val parts = line.split(" | ")
                val topic = parts.getOrNull(1)?.ifBlank { "general" } ?: "general"
                groups.getOrPut(topic) { mutableListOf() }.add(line)
            }
        }
        notes.all().forEach { note ->
            groups.getOrPut("saved") { mutableListOf() }
                .add("NOTE | ${note.title} | ${note.body} | ${note.url}")
        }
        val text = buildString {
            appendLine("Watson research for $day")
            appendLine()
            if (groups.isEmpty()) appendLine("Nothing has been saved today.")
            groups.forEach { (topic, lines) ->
                appendLine("## $topic")
                lines.forEach { appendLine(it) }
                appendLine()
            }
        }
        gathered.writeText(text)
        return gathered
    }

    fun spokenSummary(file: File): String {
        if (!file.exists()) return "There is no research document for today yet."
        val text = file.readText()
        val subjects = Regex("""(?m)^## (.+)$""").findAll(text).map { it.groupValues[1] }.toList()
        val notes = text.lines().count { it.contains("NOTE |") || it.contains(" | note | ") }
        val pages = text.lines().count { it.contains(" | page | ") || it.contains(" | section | ") }
        val questions = text.lines().count { it.contains(" | question | ") }
        val subjectBit = if (subjects.isEmpty()) "no subjects yet" else subjects.joinToString(", ")
        return "Today's research has $questions questions, $notes notes, and $pages saved pages, grouped as $subjectBit."
    }

    fun todayFile(): File = gathered
}
