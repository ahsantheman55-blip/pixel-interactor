package uk.pixelinteractor.app.talk

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WatsonLog {
    @Volatile
    private var context: Context? = null
    @Volatile
    private var fallbackFile: File? = null
    @Volatile
    var lastPlace: String = ""
        private set
    @Volatile
    var lastBlock: String = ""
        private set

    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK)
    private val lock = Any()

    fun attach(app: Context) {
        context = app.applicationContext
        step("", "logger", "started", true)
    }

    fun heard(text: String) {
        step(text, "collected", "heard", true)
    }

    fun block(heard: String, detail: String) {
        lastBlock = scrub(detail)
        step(heard, "blocked", lastBlock, false)
    }

    fun step(heard: String, stage: String, detail: String, ok: Boolean) {
        val line = "${stamp.format(Date())} | heard=${scrub(heard)} | step=$stage | ${if (ok) "worked" else "failed"} | ${scrub(detail)}"
        synchronized(lock) {
            try {
                write(line)
            } catch (_: Exception) {
                try {
                    fallback()?.appendText(line + "\n")
                } catch (_: Exception) {
                }
            }
        }
    }

    fun readAll(): String {
        val ctx = context
        if (ctx != null) {
            try {
                val file = File(ctx.filesDir, "watson-log-copy.txt")
                if (file.exists()) return file.readText()
            } catch (_: Exception) {
            }
        }
        return try {
            fallback()?.takeIf { it.exists() }?.readText().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun screenshotNote(name: String) {
        step("", "screenshot", name, true)
    }

    private fun write(line: String) {
        val ctx = context
        if (ctx == null) {
            fallback()?.appendText(line + "\n")
            return
        }
        val copy = File(ctx.filesDir, "watson-log-copy.txt")
        copy.appendText(line + "\n")
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "watson-log.txt")
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Watson")
            }
            val resolver = ctx.contentResolver
            val existing = findDownload(ctx, "Download/Watson/", "watson-log.txt")
                ?: findDownload(ctx, "Download/", "watson-log.txt")
            if (existing != null) {
                resolver.openOutputStream(existing, "wa")?.use { it.write((line + "\n").toByteArray()) }
                lastPlace = "Download/Watson"
                return
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { stream ->
                    if (copy.exists()) stream.write(copy.readBytes())
                    else stream.write((line + "\n").toByteArray())
                }
                lastPlace = "Download/Watson"
                return
            }
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download")
            val fallbackUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (fallbackUri != null) {
                resolver.openOutputStream(fallbackUri)?.use { it.write(copy.readBytes()) }
                lastPlace = "Downloads"
                return
            }
        }
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val folder = File(downloads, "Watson")
        if (folder.exists() || folder.mkdirs()) {
            File(folder, "watson-log.txt").appendText(line + "\n")
            lastPlace = folder.absolutePath
            return
        }
        File(downloads, "watson-log.txt").appendText(line + "\n")
        lastPlace = downloads.absolutePath
    }

    private fun findDownload(ctx: Context, path: String, name: String): android.net.Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        val projection = arrayOf(MediaStore.Downloads._ID)
        ctx.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
            arrayOf(path, name),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
            }
        }
        return null
    }

    private fun fallback(): File? {
        fallbackFile?.let { return it }
        val ctx = context ?: return null
        val file = File(ctx.filesDir, "watson-log.txt")
        fallbackFile = file
        return file
    }

    fun scrub(raw: String): String {
        var text = raw.replace('\n', ' ').replace('\r', ' ')
        val secrets = listOf("password", "passwd", "api key", "apikey", "token", "secret")
        secrets.forEach { word ->
            if (text.contains(word, true)) text = "[sensitive omitted]"
        }
        return text.take(400)
    }
}
