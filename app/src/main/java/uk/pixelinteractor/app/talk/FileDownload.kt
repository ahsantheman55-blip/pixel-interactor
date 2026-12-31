package uk.pixelinteractor.app.talk

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment

object FileDownload {
    fun save(context: Context, url: String, title: String): String {
        if (!url.startsWith("http")) return "That is not a downloadable web address."
        if (url.contains("youtube.com") || url.contains("youtu.be")) {
            return "I will not download YouTube media. YouTube downloads stay in the YouTube app."
        }
        return try {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(title.ifBlank { "Watson download" })
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName(title, url))
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            "Saving to the Downloads folder as ${safeName(title, url)}."
        } catch (e: Exception) {
            "The download failed. ${e.message ?: "No details."}"
        }
    }

    fun safeName(title: String, url: String): String {
        val base = title.ifBlank { url.substringAfterLast('/') }.replace(Regex("[^A-Za-z0-9._-]"), "_").take(60)
        return base.ifBlank { "watson-download" }
    }
}
