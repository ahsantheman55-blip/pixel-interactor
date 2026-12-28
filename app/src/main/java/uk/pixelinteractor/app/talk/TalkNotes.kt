package uk.pixelinteractor.app.talk

import java.io.File

class TalkNotes(private val file: File) {
    data class Note(val title: String, val url: String, val body: String)

    fun add(title: String, url: String, body: String): Int {
        val notes = all().toMutableList()
        notes += Note(title, url, body.trim())
        write(notes)
        return notes.size
    }

    fun all(): List<Note> {
        if (!file.exists()) return emptyList()
        return file.readText().split("\n---\n").mapNotNull { block ->
            val lines = block.trim().lines()
            if (lines.isEmpty() || lines[0].isBlank()) return@mapNotNull null
            Note(
                lines.getOrNull(0).orEmpty().removePrefix("TITLE:"),
                lines.getOrNull(1).orEmpty().removePrefix("URL:"),
                lines.drop(2).joinToString("\n")
            )
        }
    }

    fun deleteLast(): Boolean {
        val notes = all().toMutableList()
        if (notes.isEmpty()) return false
        notes.removeAt(notes.lastIndex)
        write(notes)
        return true
    }

    fun readAloud(): String {
        val notes = all()
        if (notes.isEmpty()) return "You have no saved notes."
        return notes.mapIndexed { index, note ->
            "${index + 1}. ${note.title}. ${note.body.take(240)}"
        }.joinToString(" ")
    }

    private fun write(notes: List<Note>) {
        file.parentFile?.mkdirs()
        file.writeText(notes.joinToString("\n---\n") { "TITLE:${it.title}\nURL:${it.url}\n${it.body}" })
    }
}
