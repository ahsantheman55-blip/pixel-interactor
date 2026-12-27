package uk.pixelinteractor.app.research

import org.json.JSONArray
import org.json.JSONObject
import uk.pixelinteractor.app.store.DayPlan
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional online reasoning. The API key is never built into the app.
 * Without a key, or without a network, callers must use the local fallback.
 *
 * Model name is grok-4.7, the latest generally available xAI chat model
 * listed on the current xAI models page.
 */
object GrokClient {
    const val MODEL = "grok-4.7"
    private const val ENDPOINT = "https://api.x.ai/v1/chat/completions"

    data class Reply(val ok: Boolean, val text: String, val error: String = "")

    fun ask(apiKey: String, prompt: String, timeoutMs: Int = 25000): Reply {
        return complete(apiKey, prompt, structured = false, timeoutMs)
    }

    fun askPlan(apiKey: String, prompt: String, day: String, timeoutMs: Int = 25000): Pair<Reply, DayPlan?> {
        val reply = complete(apiKey, prompt, structured = true, timeoutMs)
        if (!reply.ok) return reply to null
        return reply to GrokPlanParser.parse(reply.text, prompt, day)
    }

    private fun complete(apiKey: String, prompt: String, structured: Boolean, timeoutMs: Int): Reply {
        if (apiKey.isBlank()) {
            return Reply(false, "", "No Grok key is stored. Watson can still reason from saved notes.")
        }
        return try {
            val system = if (structured) {
                """
                You help a blind British screen-reader user. Be concise, practical, and honest about limits.
                Prefer accessible sources. Never invent that you opened a page.
                Reply with JSON only, no markdown, using this shape:
                {"nudge":"one or two sentences of reasoning","discipline":"short name","criteria":"the request",
                "items":[{"title":"...","summary":"snappy summary","url":"https://... or empty"}],
                "steps":["short step"],
                "instructions":["what Watson should do next, such as open a URL, search YouTube by link, save a page, or read an item"]}
                Give as many useful items as the research produces. Do not stop at 10 if more are warranted.
                Instructions must be things a phone navigator can try: open a URL, YouTube search by link, save, read, or speak a next step.
                """.trimIndent()
            } else {
                "You help a blind British screen-reader user. Be concise, practical, and honest about limits. Prefer accessible sources. Never invent that you opened a page."
            }
            val body = JSONObject()
                .put("model", MODEL)
                .put(
                    "messages",
                    JSONArray()
                        .put(JSONObject().put("role", "system").put("content", system))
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
