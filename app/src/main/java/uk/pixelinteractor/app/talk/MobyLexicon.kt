package uk.pixelinteractor.app.talk

import android.content.Context
import java.util.zip.GZIPInputStream

object MobyLexicon {
    @Volatile
    private var table: Map<String, List<String>>? = null

    fun synonyms(context: Context?, word: String): List<String> {
        val key = word.lowercase().trim()
        if (key.isBlank()) return emptyList()
        val map = table ?: load(context).also { table = it }
        return map[key].orEmpty()
    }

    fun load(context: Context?): Map<String, List<String>> {
        table?.let { return it }
        if (context == null) return emptyMap()
        return try {
            val stream = try {
                context.assets.open("moby-thesaurus.txt")
            } catch (_: Exception) {
                GZIPInputStream(context.assets.open("moby-thesaurus.txt.gz"))
            }
            stream.bufferedReader().use { reader ->
                val out = HashMap<String, List<String>>(32000)
                reader.lineSequence().forEach { line ->
                    val parts = line.split(',').map { it.trim() }.filter { it.isNotBlank() }
                    if (parts.size >= 2) out[parts.first().lowercase()] = parts.drop(1)
                }
                table = out
                out
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun suggest(context: Context?, word: String, limit: Int = 8): String {
        val hits = synonyms(context, word).take(limit)
        return if (hits.isEmpty()) "I have no synonyms for $word."
        else "Suggestions for $word: ${hits.joinToString(", ")}."
    }
}
