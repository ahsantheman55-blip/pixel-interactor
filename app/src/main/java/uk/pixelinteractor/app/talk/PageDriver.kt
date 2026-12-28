package uk.pixelinteractor.app.talk

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject

class PageDriver(
    private val webView: WebView,
    private val onPage: (Snapshot) -> Unit
) {
    data class Snapshot(
        val title: String,
        val url: String,
        val text: String,
        val headings: List<String>,
        val links: List<Pair<String, String>>,
        val controls: List<String>
    )

    private val main = Handler(Looper.getMainLooper())
    var last: Snapshot? = null
        private set
    var pageOpen: Boolean = false
        private set

    @SuppressLint("SetJavaScriptEnabled")
    fun prepare() {
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                pageOpen = true
                webView.visibility = android.view.View.VISIBLE
                refresh { snap -> if (snap != null) onPage(snap) }
            }
        }
    }

    fun open(url: String) {
        pageOpen = true
        webView.visibility = android.view.View.VISIBLE
        webView.loadUrl(url)
    }

    fun back(): Boolean {
        if (!webView.canGoBack()) return false
        webView.goBack()
        return true
    }

    fun forward(): Boolean {
        if (!webView.canGoForward()) return false
        webView.goForward()
        return true
    }

    fun reload() {
        webView.reload()
    }

    fun refresh(done: (Snapshot?) -> Unit) {
        eval(PageScripts.SNAPSHOT) { raw ->
            val snap = parseSnapshot(raw)
            if (snap != null) last = snap
            done(snap)
        }
    }

    fun eval(script: String, done: (String) -> Unit) {
        main.post {
            webView.evaluateJavascript(script) { raw -> done(decode(raw)) }
        }
    }

    fun extractSerp(done: (List<Pair<String, String>>) -> Unit) {
        eval(PageScripts.SERP) { raw ->
            val hits = mutableListOf<Pair<String, String>>()
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val title = item.optString("title")
                    val url = item.optString("url")
                    if (title.isNotBlank() && url.startsWith("http")) hits += title to url
                }
            } catch (_: Exception) {
            }
            done(hits)
        }
    }

    private fun parseSnapshot(raw: String): Snapshot? {
        return try {
            val obj = JSONObject(raw)
            val headings = mutableListOf<String>()
            val headingArr = obj.optJSONArray("headings") ?: JSONArray()
            for (i in 0 until headingArr.length()) {
                headings += headingArr.optJSONObject(i)?.optString("text").orEmpty()
            }
            val links = mutableListOf<Pair<String, String>>()
            val linkArr = obj.optJSONArray("links") ?: JSONArray()
            for (i in 0 until linkArr.length()) {
                val item = linkArr.optJSONObject(i) ?: continue
                links += item.optString("title") to item.optString("href")
            }
            val controls = mutableListOf<String>()
            val controlArr = obj.optJSONArray("controls") ?: JSONArray()
            for (i in 0 until controlArr.length()) {
                val item = controlArr.optJSONObject(i) ?: continue
                controls += "${item.optInt("n")}. ${item.optString("label")} ${item.optString("type")} ${item.optString("value")}".trim()
            }
            Snapshot(
                obj.optString("title"),
                obj.optString("url"),
                obj.optString("text"),
                headings.filter { it.isNotBlank() },
                links,
                controls
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun decode(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return try {
            JSONObject("{\"v\":$raw}").optString("v")
        } catch (_: Exception) {
            raw.trim('"')
        }
    }
}
