package uk.pixelinteractor.app.talk

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Talks to Sage: the assistant persona served by PocketPal AI's local API server.
 * PocketPal docs (docs/local-api-server.md): GET /v1/models, POST /v1/chat/completions,
 * default http://127.0.0.1:8080/v1, optional "Authorization: Bearer <key>".
 * The served model is whichever model is loaded in PocketPal; the model field is sent for compatibility.
 */
object SageClient {
    sealed class Result {
        data class Ok(val content: String) : Result()
        data class Unreachable(val detail: String) : Result()
        data class Failed(val detail: String) : Result()
    }

    const val UNREACHABLE_SPEECH = "I can't reach Sage. Turn on PocketPal's local server."

    fun check(context: Context): Result {
        if (!SageSettings.enabled(context)) return Result.Unreachable("Sage is switched off in Watson settings")
        return try {
            val conn = open(context, SageSettings.baseUrl(context) + "/models", "GET")
            val code = conn.responseCode
            val body = read(conn, code)
            conn.disconnect()
            when (code) {
                200 -> {
                    val data = JSONObject(body).optJSONArray("data")
                    if (data == null || data.length() == 0) Result.Failed("no model loaded in PocketPal")
                    else Result.Ok(data.optJSONObject(0)?.optString("id").orEmpty())
                }
                401 -> Result.Failed("PocketPal rejected the API key")
                503 -> Result.Failed("no model loaded in PocketPal")
                else -> Result.Failed("PocketPal answered " + code)
            }
        } catch (e: Exception) {
            Result.Unreachable(e.javaClass.simpleName + ": " + (e.message ?: ""))
        }
    }

    fun chat(context: Context, system: String, user: String, maxTokens: Int = 220): Result {
        if (!SageSettings.enabled(context)) return Result.Unreachable("Sage is switched off in Watson settings")
        val payload = requestBody(system, user, SageSettings.model(context), maxTokens)
        return try {
            val conn = open(context, SageSettings.baseUrl(context) + "/chat/completions", "POST")
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = read(conn, code)
            conn.disconnect()
            when (code) {
                200 -> {
                    val content = parseContent(body)
                    if (content.isBlank()) Result.Failed("Sage gave an empty reply") else Result.Ok(content)
                }
                401 -> Result.Failed("PocketPal rejected the API key")
                503 -> Result.Failed("no model loaded in PocketPal")
                else -> Result.Failed("PocketPal answered " + code)
            }
        } catch (e: java.net.ConnectException) {
            Result.Unreachable("connect: " + (e.message ?: ""))
        } catch (e: java.net.NoRouteToHostException) {
            Result.Unreachable("no route: " + (e.message ?: ""))
        } catch (e: java.net.UnknownHostException) {
            Result.Unreachable("unknown host: " + (e.message ?: ""))
        } catch (e: Exception) {
            Result.Failed(e.javaClass.simpleName + ": " + (e.message ?: ""))
        }
    }

    fun requestBody(system: String, user: String, model: String, maxTokens: Int): String {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", user))
        val body = JSONObject()
            .put("messages", messages)
            .put("max_tokens", maxTokens)
            .put("temperature", 0.1)
            .put("stream", false)
            .put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
        if (model.isNotBlank()) body.put("model", model)
        return body.toString()
    }

    fun parseContent(body: String): String {
        return try {
            val choices = JSONObject(body).optJSONArray("choices") ?: return ""
            val message = choices.optJSONObject(0)?.optJSONObject("message") ?: return ""
            message.optString("content").trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun open(context: Context, url: String, method: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 2500
        conn.readTimeout = 45000
        conn.setRequestProperty("Accept", "application/json")
        val key = SageSettings.apiKey(context)
        if (key.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer " + key)
        return conn
    }

    private fun read(conn: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    }
}
