package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional online reasoning. The API key is never built into the app.
 * Without a key, or without a network, callers must use the local fallback.
 */
object GrokClient {
    private const val ENDPOINT = "https://api.x.ai/v1/chat/completions"
    private const val MODEL = "grok-2-latest"

    data class Reply(val ok: Boolean, val text: String, val error: String = "")

    fun ask(apiKey: String, prompt: String, timeoutMs: Int = 25000): Reply {
        if (apiKey.isBlank()) {
            return Reply(false, "", "No Grok key is stored. Watson can still reason from saved notes.")
        }
        return try {
            val body = JSONObject()
                .put("model", MODEL)
                .put(
                    "messages",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("role", "system")
                                .put("content", "You help a blind British screen-reader user. Be concise, practical, and honest about limits. Prefer accessible sources. Never invent that you opened a page.")
                        )
                        .put(JSONObject().put("role", "user").put("content", prompt))
                )
            val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            connection.disconnect()
            if (code !in 200..299) {
                return Reply(false, "", "Grok answered $code. Watson will use saved notes instead.")
            }
            val text = JSONObject(raw)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
                .trim()
            if (text.isBlank()) Reply(false, "", "Grok returned no text.")
            else Reply(true, text)
        } catch (e: Exception) {
            Reply(false, "", e.message ?: "The Grok call failed.")
        }
    }
}
