package uk.pixelinteractor.app.talk

import android.content.Context

/** Editable Sage (PocketPal local server) settings. */
object SageSettings {
    const val DEFAULT_HOST = "127.0.0.1"
    const val DEFAULT_PORT = 8080
    const val DEFAULT_MODEL = ""

    private fun prefs(context: Context) = context.getSharedPreferences("watson_sage", Context.MODE_PRIVATE)

    fun host(context: Context): String =
        prefs(context).getString("host", DEFAULT_HOST)?.trim()?.ifBlank { DEFAULT_HOST } ?: DEFAULT_HOST

    fun port(context: Context): Int = prefs(context).getInt("port", DEFAULT_PORT)

    fun model(context: Context): String = prefs(context).getString("model", DEFAULT_MODEL)?.trim().orEmpty()

    fun apiKey(context: Context): String = prefs(context).getString("api_key", "")?.trim().orEmpty()

    fun enabled(context: Context): Boolean = prefs(context).getBoolean("enabled", true)

    fun save(context: Context, host: String, port: String, model: String, apiKey: String?) {
        val cleanHost = host.trim().removePrefix("http://").removePrefix("https://").substringBefore("/").substringBefore(":")
            .ifBlank { DEFAULT_HOST }
        val cleanPort = port.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: DEFAULT_PORT
        val edit = prefs(context).edit()
            .putString("host", cleanHost)
            .putInt("port", cleanPort)
            .putString("model", model.trim())
        if (apiKey != null) edit.putString("api_key", apiKey.trim())
        edit.apply()
    }

    fun baseUrl(context: Context): String = "http://" + host(context) + ":" + port(context) + "/v1"
}
