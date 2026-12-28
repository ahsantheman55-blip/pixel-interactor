package uk.pixelinteractor.app

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import uk.pixelinteractor.app.research.AiBrowserRoute

class AiWebPane(
    private val webView: WebView,
    private val onReady: (String) -> Unit,
    private val onBlocked: (String) -> Unit
) {
    var currentUrl: String = ""
        private set
    @Volatile var playbackSeconds: Int = 0
        private set
    private var pollingYoutube = false
    private var pendingPrompt: String = ""
    private var announcedUrl: String = ""
    private val main = Handler(Looper.getMainLooper())

    @SuppressLint("SetJavaScriptEnabled")
    fun prepare() {
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(webView, true)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.userAgentString = webView.settings.userAgentString.replace("; wv", "")
        webView.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                CookieManager.getInstance().flush()
                val loaded = url.orEmpty()
                view?.evaluateJavascript("(function(){return (location.href || '') + ' ' + (document.body ? document.body.innerText : '');})()") { raw ->
                    val text = decodeJs(raw)
                    if (AiBrowserRoute.looksBlocked(text) || AiBrowserRoute.looksBlocked(loaded)) {
                        onBlocked(loaded)
                    } else {
                        focusAndInsert(0, loaded)
                    }
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val next = request?.url?.toString().orEmpty()
                if (AiBrowserRoute.looksBlocked(next)) {
                    onBlocked(next)
                    return true
                }
                return false
            }
        }
    }

    fun open(url: String, prompt: String = "") {
        currentUrl = url
        pendingPrompt = prompt
        announcedUrl = ""
        webView.visibility = android.view.View.VISIBLE
        webView.loadUrl(url)
    }

    fun hide() {
        pollingYoutube = false
        webView.visibility = android.view.View.GONE
    }

    fun openYoutube(videoId: String, startSeconds: Int) {
        pollingYoutube = true
        pendingPrompt = ""
        announcedUrl = ""
        val start = startSeconds.coerceAtLeast(0)
        currentUrl = "https://www.youtube.com/embed/$videoId?autoplay=1&start=$start&playsinline=1&enablejsapi=1"
        webView.visibility = android.view.View.VISIBLE
        webView.loadUrl(currentUrl)
        pollPlayback()
    }

    private fun pollPlayback() {
        if (!pollingYoutube) return
        webView.evaluateJavascript(
            """
            (function(){
              var v = document.querySelector('video');
              if (v && !isNaN(v.currentTime)) return String(Math.floor(v.currentTime));
              return '0';
            })()
            """.trimIndent()
        ) { raw ->
            playbackSeconds = decodeJs(raw).toIntOrNull() ?: playbackSeconds
            if (pollingYoutube) main.postDelayed({ pollPlayback() }, 1000)
        }
    }

    fun focusPrompt() {
        focusAndInsert(0, currentUrl)
    }

    private fun focusAndInsert(attempt: Int, loaded: String) {
        webView.requestFocus()
        val promptJson = JSONObject.quote(pendingPrompt)
        webView.evaluateJavascript(
            """
            (function(){
              var prompt = $promptJson;
              var nodes = Array.prototype.slice.call(document.querySelectorAll('textarea, [contenteditable="true"], input[type="text"], input[type="search"]'));
              var visible = nodes.filter(function(el){
                var r = el.getBoundingClientRect();
                return r.width > 20 && r.height > 10;
              });
              var el = visible[visible.length - 1] || nodes[0];
              if (!el) return 'missing';
              el.focus();
              if (el.isContentEditable) {
                el.textContent = prompt;
                el.dispatchEvent(new InputEvent('input', {bubbles: true, data: prompt}));
              } else {
                el.value = prompt;
                el.dispatchEvent(new Event('input', {bubbles: true}));
              }
              return 'focused';
            })()
            """.trimIndent()
        ) { raw ->
            val result = decodeJs(raw)
            if (result.contains("focused")) {
                if (announcedUrl != loaded) {
                    announcedUrl = loaded
                    onReady(loaded)
                }
            } else if (attempt < 4) {
                main.postDelayed({ focusAndInsert(attempt + 1, loaded) }, 400)
            } else if (announcedUrl != loaded) {
                announcedUrl = loaded
                onReady(loaded)
            }
        }
    }

    fun captureReply(done: (String) -> Unit) {
        val promptJson = JSONObject.quote(pendingPrompt)
        webView.evaluateJavascript(
            """
            (function(){
              var prompt = $promptJson;
              var clone = document.body ? document.body.cloneNode(true) : null;
              if (!clone) return '';
              var junk = clone.querySelectorAll('nav, header, footer, aside, [role=navigation], [role=banner], [role=contentinfo], script, style');
              for (var i = 0; i < junk.length; i++) junk[i].remove();
              var blocks = clone.querySelectorAll('[data-message-author-role="assistant"], .prose, article');
              var text = '';
              if (blocks.length) text = (blocks[blocks.length - 1].innerText || '').trim();
              if (!text) {
                var main = clone.querySelector('main, [role=main]') || clone;
                var kids = Array.prototype.slice.call(main.children || []);
                for (var k = kids.length - 1; k >= 0; k--) {
                  var piece = (kids[k].innerText || '').trim();
                  if (piece.length > 40) { text = piece; break; }
                }
                if (!text) {
                  var all = (main.innerText || '').trim();
                  text = all.length > 3000 ? all.slice(-3000) : all;
                }
              }
              if (prompt && text.indexOf(prompt) === 0) text = text.slice(prompt.length).trim();
              return text;
            })()
            """.trimIndent()
        ) { raw -> done(decodeJs(raw)) }
    }

    private fun decodeJs(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return raw.trim().removePrefix("\"").removeSuffix("\"")
            .replace("\\n", "\n")
            .replace("\\\"", "\"")
            .replace("\\u003C", "<")
    }
}
