package uk.pixelinteractor.app.talk

/**
 * Sage only interprets loose phrasing and words a short transition.
 * Code holds state and does the launch, search, handover and checks.
 */
object SagePlan {
    enum class Action { LAUNCH_APP, GOOGLE_SEARCH, ASK_GROK, HANDOVER, NONE }

    data class Plan(
        val action: Action,
        val app: String = "",
        val query: String = "",
        val say: String = ""
    )

    const val SYSTEM =
        "You are Sage, the interpreter inside Watson, a voice assistant for a blind user. " +
        "You do not answer questions or state facts. You only decide what Watson should do with the user's words. " +
        "Reply with one JSON object and nothing else, with keys action, app, query, say. " +
        "action is one of: launch_app (the user wants an app opened), google_search (the user wants to search the web), " +
        "ask_grok (the user wants Grok, research, or a question answered by an AI), " +
        "handover (the user wants text or a query passed into another app such as YouTube, Maps, Gmail, WhatsApp or Chrome), none (none of these). " +
        "app is the app name as people say it, or empty. query is the cleaned search words or text to pass, or empty. " +
        "say is a short calm British transition of at most eight words, or empty. " +
        "Examples: \"could you fire up the video app\" -> {\"action\":\"launch_app\",\"app\":\"YouTube\",\"query\":\"\",\"say\":\"Opening YouTube.\"}. " +
        "\"I wonder who built the iron bridge\" -> {\"action\":\"google_search\",\"app\":\"\",\"query\":\"who built the iron bridge\",\"say\":\"Searching Google.\"}."

    fun userMessage(heard: String, installedApps: List<String>): String {
        val apps = installedApps.take(80).joinToString(", ")
        return "Installed apps: " + apps + "\nUser said: " + heard
    }

    fun parse(reply: String): Plan {
        val start = reply.indexOf('{')
        val end = reply.lastIndexOf('}')
        if (start < 0 || end <= start) return Plan(Action.NONE)
        return try {
            val json = org.json.JSONObject(reply.substring(start, end + 1))
            val action = when (json.optString("action").trim().lowercase()) {
                "launch_app", "launch", "open_app" -> Action.LAUNCH_APP
                "google_search", "search", "web_search" -> Action.GOOGLE_SEARCH
                "ask_grok", "grok", "research" -> Action.ASK_GROK
                "handover", "hand_over", "share" -> Action.HANDOVER
                else -> Action.NONE
            }
            Plan(
                action = action,
                app = clean(json.optString("app")),
                query = clean(json.optString("query")),
                say = clean(json.optString("say")).take(80)
            )
        } catch (_: Exception) {
            Plan(Action.NONE)
        }
    }

    private fun clean(value: String): String {
        val v = value.trim()
        return if (v.equals("null", true) || v.equals("none", true)) "" else v
    }

    /** Loose launch phrasing that the fixed commands do not cover, e.g. "fire up youtube". */
    fun looseLaunchTarget(text: String): String? {
        val t = Watson10.stripFiller(text)
        val leads = listOf(
            "fire up ", "bring up ", "boot up ", "boot ", "pull up ", "switch to ", "hop into ",
            "hop over to ", "jump into ", "take me into ", "get me ", "i want ", "can i have ",
            "lets open ", "let's open ", "start up ", "load up ", "load ", "run "
        )
        for (lead in leads) {
            if (t.startsWith(lead)) {
                val rest = t.removePrefix(lead).removePrefix("the ").trim()
                    .removeSuffix(" app").removeSuffix(" please").trim()
                if (rest.isNotBlank() && rest.split(" ").size <= 4) return rest
            }
        }
        return null
    }

    /** Loose web search phrasing, e.g. "google the weather in leeds", "look up tides". */
    fun looseSearchQuery(text: String): String? {
        val t = Watson10.stripFiller(text)
        val leads = listOf(
            "google ", "search google for ", "search the web for ", "search online for ", "look up ",
            "look for ", "web search ", "find out about ", "search for ", "search "
        )
        for (lead in leads) {
            if (t.startsWith(lead)) {
                val rest = t.removePrefix(lead).trim()
                if (rest.isNotBlank()) return rest
            }
        }
        return null
    }

    fun grokQuery(text: String): String? {
        val t = Watson10.stripFiller(text)
        val leads = listOf("ask grok ", "ask grok about ", "grok ", "take this to grok ", "put this to grok ")
        for (lead in leads.sortedByDescending { it.length }) {
            if (t.startsWith(lead)) {
                val rest = t.removePrefix(lead).removePrefix("about ").trim()
                if (rest.isNotBlank()) return rest
            }
        }
        return null
    }

    /** Pick the installed app whose label best matches a spoken name. Code decides, not Sage. */
    fun bestApp(spoken: String, apps: List<Pair<String, String>>): Pair<String, String>? {
        val want = spoken.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
            .removeSuffix(" app").trim()
        if (want.isBlank()) return null
        apps.firstOrNull { norm(it.first) == want }?.let { return it }
        apps.firstOrNull { norm(it.first).startsWith(want) || want.startsWith(norm(it.first)) && norm(it.first).length >= 3 }?.let { return it }
        apps.firstOrNull { norm(it.first).contains(want) }?.let { return it }
        val words = want.split(" ").filter { it.length > 2 }
        if (words.isEmpty()) return null
        return apps.map { it to words.count { w -> norm(it.first).contains(w) } }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first
    }

    private fun norm(label: String): String =
        label.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    fun referenceLinks(text: String): List<String> =
        Regex("https?://[^\\s<>\"')\\]]+").findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ':', ')') }
            .distinct()
            .toList()
}
