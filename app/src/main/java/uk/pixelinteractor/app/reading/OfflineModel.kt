package uk.pixelinteractor.app.reading

import android.content.Context
import java.io.File

/**
 * Place to load a phone-side model. A 2 GB model is not bundled in this APK.
 * If a file is present, Watson records the path and uses local reasoning.
 */
object OfflineModel {
    fun defaultDir(context: Context): File = File(context.filesDir, "watson-offline-model")

    fun findModel(context: Context, savedPath: String): File? {
        val candidates = mutableListOf<File>()
        if (savedPath.isNotBlank()) candidates += File(savedPath)
        val dir = defaultDir(context)
        if (dir.isDirectory) dir.listFiles()?.let { candidates += it }
        return candidates.firstOrNull { it.isFile && it.length() > 0 }
    }

    fun status(context: Context, savedPath: String): String {
        val model = findModel(context, savedPath)
        return if (model == null) {
            "No offline model file is on this phone. The APK does not contain a 2 GB model. Local thinking uses stored notes, lists, habits, and plans. Put a model file in the Watson offline-model folder if you add one later."
        } else {
            "An offline model file is present at ${model.name}, ${model.length()} bytes. Watson can use it as the local thinking path. This build still does not claim the file is a full Grok."
        }
    }
}
