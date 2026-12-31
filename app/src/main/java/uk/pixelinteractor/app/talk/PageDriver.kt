package uk.pixelinteractor.app.talk

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject

class PageDriver(
    private val webView: WebView,
    private val onPage: (Snapshot) -> Unit,
    private val onError: (String) -> Unit = {},
    private val onExternal: (String) -> Unit = {}
) {
    data class Link(val title: String, val url: String, val index: Int)
    data class Snapshot(
        val title: String,
        val url: String,
        val text: String,
        val headings: List<String>,
        val links: List<Link>,
        val controls: List<String>,
        val nextUrl: String = ""
    )

    private val main = Handler(Looper.getMainLooper())
    var last: Snapshot? = null
        private set
    var pageOpen: Boolean = false
        private set
    private var lastFinishedUrl: String = ""
    private var lastFinishedAt: Long = 0

    @SuppressLint("SetJavaScriptEnabled")
    fun prepare() {
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.isFocusable = false
        webView.isFocusableInTouchMode = false
        holdSearchPages(true)
        presetGoogleConsent()
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.settings.setSupportMultipleWindows(false)
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = httpsUrl(request?.url?.toString().orEmpty())
                if (url.startsWith("https://")) {
                    if (request?.url?.toString().orEmpty().startsWith("http://")) {
                        webView.loadUrl(url)
                        return true
                    }
                    return false
                }
                if (url.isNotBlank() && request?.isForMainFrame == true) onExternal(url)
                return url.isNotBlank()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val loaded = url.orEmpty()
                val now = System.currentTimeMillis()
                if (loaded == lastFinishedUrl && now - lastFinishedAt < 1200) return
                lastFinishedUrl = loaded
                lastFinishedAt = now
                pageOpen = true
                webView.visibility = android.view.View.VISIBLE
                refresh { snap -> if (snap != null) onPage(snap) }
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    val description = error?.description?.toString().orEmpty()
                    if (description.contains("ERR_ABORTED")) return
                    onError("The page did not load. ${description.ifBlank { "The site could not be opened." }}")
                }
            }
        }
    }

    fun open(url: String) {
        pageOpen = true
        lastFinishedUrl = ""
        webView.visibility = android.view.View.VISIBLE
        if (url.contains("google.")) {
            webView.settings.userAgentString = DESKTOP_UA
        } else if (webView.settings.userAgentString == DESKTOP_UA) {
            webView.settings.userAgentString = null
        }
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.loadUrl(httpsUrl(url))
    }

    fun holdSearchPages(hold: Boolean) {
        webView.importantForAccessibility = if (hold) {
            android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        webView.isFocusable = !hold
        webView.isFocusableInTouchMode = !hold
    }

    private fun presetGoogleConsent() {
        try {
            CookieManager.getInstance().setCookie("https://www.google.com", "SOCS=CAESHAgBEhJnd3NfMjAyNDA1MjktMF9SQzIaAmVuIAEaBgiA_LyuBg; Domain=.google.com; Path=/")
            CookieManager.getInstance().flush()
        } catch (_: Exception) {
        }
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
        lastFinishedUrl = ""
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

    var lastSerpShown: String = ""
        private set
    var lastSearchBox: String = ""
        private set
    var lastConsent: Boolean = false
        private set

    fun extractSerp(done: (consent: Boolean, hits: List<Pair<String, String>>) -> Unit) {
        eval(PageScripts.SERP) { raw ->
            val hits = mutableListOf<Pair<String, String>>()
            var consent = false
            var blocked = false
            try {
                val obj = JSONObject(raw)
                consent = obj.optBoolean("consent")
                blocked = obj.optBoolean("blocked")
                lastSerpShown = obj.optString("shown")
                lastSearchBox = obj.optString("searchBox")
                lastConsent = consent
                val array = obj.optJSONArray("hits") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val title = item.optString("title")
                    val url = SerpLinks.openable(ResearchSearch.decodeUrl(item.optString("url")))
                    if (SerpLinks.keep(title, url)) hits += title to url
                }
            } catch (_: Exception) {
            }
            done(consent, if (blocked) emptyList() else hits.distinctBy { it.second })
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
            val links = mutableListOf<Link>()
            val linkArr = obj.optJSONArray("links") ?: JSONArray()
            for (i in 0 until linkArr.length()) {
                val item = linkArr.optJSONObject(i) ?: continue
                links += Link(item.optString("title"), item.optString("href"), item.optInt("index", i))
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
                controls,
                obj.optString("next")
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        fun httpsUrl(url: String): String {
            return if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url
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
