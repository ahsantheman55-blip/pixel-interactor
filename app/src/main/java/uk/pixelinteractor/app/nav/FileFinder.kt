package uk.pixelinteractor.app.nav

import android.content.Context
import android.os.Environment

object FileFinder {
    fun findAndSpeak(context: Context, name: String): String {
        val needle = name.lowercase().trim()
        if (needle.isBlank()) return "Say find file, then part of the name."
        val roots = listOfNotNull(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            context.filesDir
        )
        val hits = roots.flatMap { dir ->
            dir.listFiles()?.toList().orEmpty()
        }.filter { it.isFile && it.name.lowercase().contains(needle) }
        if (hits.isEmpty()) {
            return "I cannot see a file called $name. Android may hide Downloads unless storage access is allowed. I looked in the places this app can read."
        }
        val names = hits.take(5).joinToString("; ") { it.name }
        return "I found $names. I can name the file. Opening every downloaded file depends on Android and the other app."
    }
}
