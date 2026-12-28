package uk.pixelinteractor.app.research

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WikiBook(private val file: File) {
    fun append(title: String, heading: String, body: String, url: String): Int {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.UK).format(Date())
        val block = buildString {
            appendLine("## $title")
            if (heading.isNotBlank()) appendLine("### $heading")
            appendLine(body.trim())
            appendLine("Source: $url")
            appendLine("Saved: $stamp")
            appendLine()
        }
        file.parentFile?.mkdirs()
        file.appendText(block)
        return count()
    }

    fun count(): Int {
        if (!file.exists()) return 0
        return file.readText().split(Regex("""(?m)^## """)).count { it.isNotBlank() }
    }

    fun readAloud(): String {
        if (!file.exists() || file.readText().isBlank()) return "Your book is empty."
        val entries = file.readText().split(Regex("""(?m)^## """)).map { it.trim() }.filter { it.isNotBlank() }
        val titles = entries.mapIndexed { index, entry ->
            "${index + 1}. ${entry.lineSequence().firstOrNull().orEmpty()}"
        }
        return "Your book has ${entries.size} saved ${if (entries.size == 1) "entry" else "entries"}. ${titles.joinToString(". ")}."
    }

    fun raw(): String = if (file.exists()) file.readText() else ""
}
