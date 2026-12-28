package uk.pixelinteractor.app

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import uk.pixelinteractor.app.research.AiBrowserRoute

class AiWebPane(
    private val webView: WebView,
    private val onReady: (String) -> Unit,
    private val onBlocked: (String) -> Unit
) {
    var currentUrl: String = ""
        private set

    @SuppressLint("SetJavaScriptEnabled")
    fun prepare() {
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(webView, true)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                CookieManager.getInstance().flush()
                val loaded = url.orEmpty()
                view?.evaluateJavascript("(function(){return document.body ? document.body.innerText : '';})()") { raw ->
                    val text = decodeJs(raw)
                    if (AiBrowserRoute.looksBlocked(text) || AiBrowserRoute.looksBlocked(loaded)) {
                        onBlocked(loaded)
                    } else {
                        focusPrompt()
                        onReady(loaded)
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

    fun open(url: String) {
        currentUrl = url
        webView.visibility = android.view.View.VISIBLE
        webView.loadUrl(url)
    }

    fun hide() {
        webView.visibility = android.view.View.GONE
    }

    fun focusPrompt() {
        webView.requestFocus()
        webView.evaluateJavascript(
            """
            (function(){
              var nodes = Array.prototype.slice.call(document.querySelectorAll('textarea, [contenteditable="true"], input[type="text"], input[type="search"]'));
              var visible = nodes.filter(function(el){
                var r = el.getBoundingClientRect();
                return r.width > 20 && r.height > 10;
              });
              var el = visible[visible.length - 1] || nodes[0];
              if (!el) return 'missing';
              el.focus();
              return 'focused';
            })()
            """.trimIndent(),
            null
        )
    }

    fun captureReply(done: (String) -> Unit) {
        webView.evaluateJavascript(
            """
            (function(){
              var clone = document.body ? document.body.cloneNode(true) : null;
              if (!clone) return '';
              var junk = clone.querySelectorAll('nav, header, footer, aside, [role=navigation], [role=banner], [role=contentinfo], script, style');
              for (var i = 0; i < junk.length; i++) junk[i].remove();
              var main = clone.querySelector('main, [role=main], article') || clone;
              return (main.innerText || '').trim();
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
