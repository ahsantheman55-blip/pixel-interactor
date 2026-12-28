package uk.pixelinteractor.app.net

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

object HtmlDeclutter {
    data class Article(
        val ok: Boolean,
        val title: String,
        val text: String,
        val paragraphs: List<String>,
        val reason: String = ""
    )

    fun extract(html: String, url: String = ""): Article {
        if (html.isBlank()) {
            return Article(false, "", "", emptyList(), "The site returned no readable text.")
        }
        val blocked = blockedReason(html)
        if (blocked != null) {
            return Article(false, "", "", emptyList(), blocked)
        }
        val doc = Jsoup.parse(html, url.ifBlank { "https://local.watson/" })
        stripJunk(doc)
        val root = pickRoot(doc)
        val paragraphs = paragraphsOf(root)
        val text = paragraphs.joinToString("\n\n")
        if (text.length < 40) {
            val jsOnly = html.contains("<script", true) && doc.body()?.text().orEmpty().length < 40
            val reason = if (jsOnly) {
                "This page looks JavaScript-only, so I could not read the article text."
            } else {
                "The site returned no readable text."
            }
            return Article(false, doc.title(), "", emptyList(), reason)
        }
        return Article(true, doc.title(), text, paragraphs)
    }

    fun visibleText(html: String): String = extract(html).text.ifBlank {
        Jsoup.parse(html).text()
    }

    fun blockedReason(html: String): String? {
        val lower = html.lowercase()
        val duckBot = lower.contains("anomaly-modal") ||
            lower.contains("bots use duckduckgo") ||
            lower.contains("unfortunately, bots use duckduckgo") ||
            (lower.contains("duckduckgo") && lower.contains("please complete the following challenge"))
        if (duckBot) return "DuckDuckGo blocked the search with a bot check."
        if (lower.contains("cf-browser-verification") || lower.contains("attention required! | cloudflare") ||
            lower.contains("please enable javascript and cookies")
        ) {
            return "The site blocked fetching, probably with a bot check."
        }
        if (lower.contains("access denied") && html.length < 2000) {
            return "The site blocked fetching."
        }
        return null
    }

    private fun stripJunk(doc: Document) {
        doc.select(
            "script, style, noscript, svg, nav, header, footer, aside, form, iframe, " +
                "[role=navigation], [role=banner], [role=contentinfo], [role=complementary], " +
                ".cookie, .cookies, .cookie-banner, .consent, #cookie, #consent, " +
                ".share, .sharing, .social, .sidebar, .advert, .ads, .ad, [id*=cookie], [class*=cookie], " +
                "[class*=consent], [class*=sidebar], [class*=advert], [id*=advert]"
        ).remove()
    }

    private fun pickRoot(doc: Document): Element {
        doc.selectFirst("article")?.let { return it }
        doc.selectFirst("main")?.let { return it }
        doc.selectFirst("[role=main]")?.let { return it }
        val candidates = doc.body()?.select("div, section")?.toList().orEmpty()
        val best = candidates.maxByOrNull { score(it) }
        return if (best != null && score(best) > 40) best else doc.body() ?: doc
    }

    private fun score(element: Element): Int {
        val text = element.text()
        val links = element.select("a").text().length
        val density = text.length - links
        val paragraphs = element.select("p").size * 20
        return density + paragraphs
    }

    private fun paragraphsOf(root: Element): List<String> {
        val blocks = root.select("h1, h2, h3, h4, p, li, blockquote")
        val parts = if (blocks.isNotEmpty()) {
            blocks.map { Parser.unescapeEntities(it.text(), false).trim() }
        } else {
            root.text().split(Regex("\\n+")).map { it.trim() }
        }
        return parts.filter { it.length > 25 }.distinct()
    }
}
