package uk.pixelinteractor.app.scout

import org.json.JSONObject
import uk.pixelinteractor.app.net.PageFetch
import uk.pixelinteractor.app.research.CurationEngine
import uk.pixelinteractor.app.research.RuleBook
import uk.pixelinteractor.app.research.WebSearch
import uk.pixelinteractor.app.talk.ResearchSearch
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object ScoutSearch {
    data class Report(
        val hits: List<ResearchSearch.Hit>,
        val query: String,
        val engine: String,
        val tried: List<String>,
        val needsWebPage: Boolean = false
    )

    fun openAlexSearch(
        query: String,
        filters: CurationEngine.Filters,
        apiKey: String,
        rules: RuleBook,
        compare: Boolean,
        dates: ScoutRouter.Dates = ScoutRouter.Dates()
    ): List<ResearchSearch.Hit> {
        val raw = openAlexRaw(query, apiKey, compare, dates)
        if (raw.isEmpty()) return emptyList()
        return rankAndFilter(raw, query, filters, rules, dedupeByUrl = true)
    }

    fun openAlexRaw(
        query: String,
        apiKey: String,
        compare: Boolean,
        dates: ScoutRouter.Dates = ScoutRouter.Dates()
    ): List<ResearchSearch.Hit> {
        val main = if (compare) {
            val (favour, against) = compareQueries(query)
            interleave(openAlex(favour, apiKey, dates), openAlex(against, apiKey, dates))
        } else openAlex(query, apiKey, dates)
        if (main.isEmpty()) return emptyList()
        val related = if (compare) emptyList() else {
            val pool = Executors.newFixedThreadPool(2)
            try {
                ScoutGate.relatedFields(query).take(3).map { field ->
                    pool.submit<List<ResearchSearch.Hit>> { openAlex("$query $field", apiKey, dates).take(2) }
                }.flatMap { await(it) }
            } finally {
                pool.shutdownNow()
            }
        }
        return interleave(main, related)
    }

    fun rankAndFilter(
        hits: List<ResearchSearch.Hit>,
        query: String,
        filters: CurationEngine.Filters,
        rules: RuleBook,
        dedupeByUrl: Boolean = false
    ): List<ResearchSearch.Hit> {
        val ranked = hits.sortedByDescending { hit ->
            val hay = "${hit.title} ${hit.snippet} ${hit.url}".lowercase()
            val includeBoost = filters.mustInclude.count { hay.contains(it.lowercase().trim('"')) } * 20
            includeBoost + relevanceQuery(query).lowercase().split(Regex("\\s+")).count { it.length >= 4 && hay.contains(it) }
        }.distinctBy { hit ->
            val host = hostOf(hit.url)
            if (dedupeByUrl || hit.url.contains("/goto") || host.contains("google.")) hit.url else host.ifBlank { hit.url }
        }
        val curated = filterScout(ranked, filters, rules)
        val explicitExclude = filters.mustExclude.isNotEmpty()
        return if (curated.isEmpty() && !explicitExclude) ranked.take(15) else curated
    }

    fun webFallback(query: String, filters: CurationEngine.Filters, rules: RuleBook): List<ResearchSearch.Hit> {
        val web = WebSearch.search(query).map {
            ResearchSearch.Hit(it.title, it.url, it.snippet, hostOf(it.url).ifBlank { "web" })
        }
        return filterScout(web, filters, rules)
    }

    fun filterScout(hits: List<ResearchSearch.Hit>, filters: CurationEngine.Filters, rules: RuleBook): List<ResearchSearch.Hit> {
        val pool = hits.map { CurationEngine.Item(it.title, it.snippet, it.url, source = it.source) }
        val excludeOnly = filters.copy(mustInclude = emptyList())
        val curated = CurationEngine.apply(pool, excludeOnly, rules, keep = pool.size.coerceAtLeast(1))
        val kept = curated.items.map { item -> ResearchSearch.Hit(item.title, item.url, item.snippet, item.source) }
        val ranked = if (filters.mustInclude.isEmpty()) kept else kept.sortedByDescending { hit ->
            val title = hit.title.lowercase()
            filters.mustInclude.count { title.contains(it.lowercase().trim('"')) }
        }
        return ranked.take(15)
    }

    fun parseOpenAlex(json: String): List<ResearchSearch.Hit> {
        return try {
            val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
            (0 until results.length()).mapNotNull { index ->
                val item = results.optJSONObject(index) ?: return@mapNotNull null
                val title = text(item, "display_name").ifBlank { text(item, "title") }
                val oa = item.optJSONObject("open_access")
                val loc = item.optJSONObject("primary_location")
                val sourceLoc = loc?.optJSONObject("source")
                val journal = sourceLoc?.let { text(it, "display_name") }.orEmpty()
                val url = text(oa, "oa_url")
                    .ifBlank { text(loc, "landing_page_url") }
                    .ifBlank { text(item, "doi") }
                    .ifBlank { text(item, "id") }
                val open = oa?.optBoolean("is_oa") == true
                if (title.isBlank() || url.isBlank()) null
                else ResearchSearch.Hit(title, url, journal.ifBlank { text(item.optJSONArray("topics")?.optJSONObject(0), "display_name") }, if (journal.isNotBlank()) journal else "OpenAlex") to open
            }.sortedByDescending { it.second }.map { it.first }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun openAlex(query: String, apiKey: String, dates: ScoutRouter.Dates = ScoutRouter.Dates()): List<ResearchSearch.Hit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
        val key = if (apiKey.isBlank()) "" else "&api_key=${URLEncoder.encode(apiKey, StandardCharsets.UTF_8)}"
        val year = ScoutRouter.openAlexFilter(dates)
        val filter = if (year.isBlank()) "" else "&filter=${URLEncoder.encode(year, StandardCharsets.UTF_8)}"
        val raw = PageFetch.get("https://api.openalex.org/works?search=$encoded&per-page=8$filter$key", timeoutMs = 8000)
        if (!raw.ok || raw.text.isBlank()) return emptyList()
        return parseOpenAlex(raw.text)
    }

    fun braveUrl(query: String): String =
        "https://search.brave.com/search?q=${URLEncoder.encode(query, StandardCharsets.UTF_8)}"

    fun mojeekUrl(query: String): String =
        "https://www.mojeek.com/search?q=${URLEncoder.encode(query, StandardCharsets.UTF_8)}"

    fun relatedEnough(hits: List<ResearchSearch.Hit>, keywords: String): Boolean {
        val ignore = setOf("best", "free", "materials")
        val keys = keywords.lowercase().split(Regex("\\s+")).filter { it.length >= 4 && it !in ignore }
        if (keys.isEmpty() || hits.isEmpty()) return hits.isNotEmpty()
        val matched = hits.count { hit ->
            val hay = "${hit.title} ${hit.snippet} ${hit.url}".lowercase()
            keys.any { hay.contains(it) }
        }
        return matched * 2 >= hits.size
    }

    fun relevanceQuery(query: String): String {
        return query.replace(Regex("(?i)\\bbest free\\b.*?\\bmaterials\\b"), " ").replace(Regex("\\s+"), " ").trim()
    }

    fun compareQueries(query: String): Pair<String, String> = "$query in favour" to "$query against"

    fun evaluateQuery(query: String): String = "$query evidence review"

    fun webQuery(query: String, subject: String): String =
        listOf(query, "best free $subject materials").filter { it.isNotBlank() }.joinToString(" ")

    fun hostOf(url: String): String = try {
        URI(url).host.orEmpty().lowercase().removePrefix("www.")
    } catch (_: Exception) {
        ""
    }

    private fun text(obj: JSONObject?, key: String): String {
        if (obj == null || obj.isNull(key)) return ""
        val value = obj.optString(key).trim()
        return if (value.equals("null", true)) "" else value
    }

    private fun await(future: java.util.concurrent.Future<List<ResearchSearch.Hit>>): List<ResearchSearch.Hit> {
        return try {
            future.get(10, TimeUnit.SECONDS)
        } catch (_: Exception) {
            future.cancel(true)
            emptyList()
        }
    }

    private fun interleave(main: List<ResearchSearch.Hit>, related: List<ResearchSearch.Hit>): List<ResearchSearch.Hit> {
        val out = mutableListOf<ResearchSearch.Hit>()
        out += main.take(3)
        out += related.take(2)
        out += main.drop(3)
        return out.distinctBy { it.url }
    }
}
