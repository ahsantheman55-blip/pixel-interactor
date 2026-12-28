package uk.pixelinteractor.app.nav

data class ParsedCommand(
    val kind: Kind,
    val argument: String = ""
) {
    enum class Kind {
        GO_TO_SLEEP,
        WAKE_UP,
        APP_SWITCHER,
        WHATS_THE_PLAN,
        SANDBOX,
        BACK_OUT,
        NEXT_ONE,
        SKIP_THIS,
        STAY_HERE,
        READ_AGAIN,
        MARK_IT,
        TAKE_ME_HOME,
        NEXT_PAGE,
        PREVIOUS_PAGE,
        HOME_PAGE,
        JUMP_FORWARD,
        JUMP_BACK,
        MAP_PAGE,
        JUMP_TO_CONTENT,
        TAP,
        READ_ONLY,
        FILL_FORM,
        CONFIRMED,
        STOP_DICTATING,
        PREVIOUS_TEXT_BOX,
        NAMED_TEXT_BOX,
        REPLACE_WORD,
        YOUTUBE_SEARCH,
        YOUTUBE_LINK,
        YOUTUBE_REFUSED,
        REMEMBER,
        TASKER,
        LIST_COMMANDS,
        LAUNCH_GEMINI,
        LAUNCH_CHATGPT,
        YES,
        NO,
        SUBMIT,
        ACROBAT,
        ACROBAT_JUMP,
        SAVE_FAVOURITE,
        BOOKMARK_CATEGORY,
        LIST_FAVOURITES,
        OPEN_FAVOURITE,
        SAVE_POSITION,
        RETURN_POSITION,
        SAVE_PAGE,
        APP_TROUBLE,
        MUSIC_RECOMMEND,
        MUSIC_LIKE,
        MUSIC_DISLIKE,
        SAVE_LIST,
        READ_LISTS,
        TAKE_NOTE,
        READ_NOTES,
        YESTERDAY_NOTES,
        DAY_JOURNAL,
        BOOKMARK_DAY,
        LIST_VOICES,
        NEXT_VOICE,
        CHOOSE_VOICE,
        SPEECH_FASTER,
        SPEECH_SLOWER,
        VOLUME,
        CHOOSE_THIS,
        SAVE_WHERE_WE_WERE,
        CARRY_ON_RESEARCH,
        RESEARCH,
        ASK_GROK,
        SKIP_GROK,
        FOLLOW_PLAN,
        LOST_REROUTE,
        LIKE_THIS,
        WHERE_WAS_I,
        RESEARCH_TRAIL,
        SAVE_RESEARCH_POINT,
        DAILY_RULES,
        NEWS_MODE,
        LAUNCH_APP,
        FIND_FILE,
        DOWNLOAD_PAGE,
        OPEN_DOWNLOADS,
        SCREEN_READER_REFUSED,
        RECALL_LIST,
        RECALL_DAY,
        RECALL_WEEK,
        RECALL_PROJECT,
        SHUFFLE_PLAYLIST,
        DISLIKE_THIS,
        DAY_TRACK,
        ENJOYMENT,
        LOCAL_RECOMMEND,
        HABITS,
        STUDY,
        MOVE_ON,
        ESCAPE,
        TANGENT,
        ITINERARY,
        STOCKTAKE,
        STAY_NUDGE,
        CONFUSED,
        NEXT_ARTICLE,
        BEST_VIDEO,
        RETRAIN,
        CHESS,
        LOAD_MODEL,
        COLLECT_IDEAS,
        CONTINUOUS_MODE,
        INTERACTIVE_MODE,
        SMALL_BREAK,
        RESUME_AFTER_BREAK,
        SITE_FEEDBACK,
        TALKBACK_BACK,
        FOLLOW_LINK,
        DOCUMENT_MAP,
        SKIP_SECTION,
        VOICE_MEMO,
        NEW_CONTACT,
        SELECT_TEXT,
        TAP_ADVICE,
        READ_LINK_LIST,
        CHESS_DIAGRAM,
        ADD_SONG,
        ADD_FILM,
        FILM_LIST,
        SONG_LIST,
        CONFIRM_ADVICE,
        SOURCE_DIRECTORY,
        READ_SCREEN,
        NEXT_SOURCE,
        PAUSE_READING,
        LOOP_DONE,
        MAKE_PLAN,
        LIGHT_RESEARCH,
        MULTI_AI_START,
        MULTI_AI_CONFIG,
        MULTI_AI_CAPTURE,
        MULTI_AI_COMPARE,
        MULTI_AI_SHUFFLE,
        MULTI_AI_WHAT,
        NANO_STATUS,
        NEW_CONVERSATION,
        OPEN_SITE,
        STOP_SPEAKING,
        WIKI_LOOKUP,
        YOUTUBE_LECTURE,
        RETURN_ARTICLE,
        READ_MORE,
        UNKNOWN
    }
}

object CommandParser {
    fun normalise(raw: String): String {
        return raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(Regex("[^a-z0-9@.+\\-:/?=&% ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun parse(raw: String): ParsedCommand {
        val text = normalise(raw)
        if (text.isEmpty()) return ParsedCommand(ParsedCommand.Kind.UNKNOWN)

        if (uk.pixelinteractor.app.research.GrokGate.refuses(text) &&
            text != "dont ring grok" && text != "do not ring grok" &&
            text != "dont use grok" && text != "do not use grok" &&
            text != "dont ask grok" && text != "do not ask grok" &&
            text != "without grok" && text != "no grok"
        ) {
            val rest = text
                .replace("dont ring grok", "")
                .replace("do not ring grok", "")
                .replace("dont use grok", "")
                .replace("do not use grok", "")
                .replace("dont ask grok", "")
                .replace("do not ask grok", "")
                .replace("without grok", "")
                .replace("no grok", "")
                .trim()
            if (rest.isNotBlank() && uk.pixelinteractor.app.research.ConversationRoute.isExplicitResearch(rest)) {
                return ParsedCommand(ParsedCommand.Kind.RESEARCH, rest)
            }
        }

        if (text in setOf(
                "back to the article", "back to wikipedia", "return to the article",
                "resume the article", "go back to where we were"
            )
        ) {
            return ParsedCommand(ParsedCommand.Kind.RETURN_ARTICLE)
        }
        uk.pixelinteractor.app.research.WikipediaReader.extractTopic(text)?.let {
            return ParsedCommand(ParsedCommand.Kind.WIKI_LOOKUP, it)
        }
        if (uk.pixelinteractor.app.research.WikipediaReader.isHomeRequest(text)) {
            return ParsedCommand(ParsedCommand.Kind.WIKI_LOOKUP, "")
        }
        if (text in setOf("read more", "next section", "keep reading")) {
            return ParsedCommand(ParsedCommand.Kind.READ_MORE)
        }
        youtubeLectureTopic(text)?.let {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_LECTURE, it)
        }

        when (text) {
            "go to sleep", "sleep", "watson sleep" -> return ParsedCommand(ParsedCommand.Kind.GO_TO_SLEEP)
            "stop", "stop speaking", "be quiet", "quiet please" -> return ParsedCommand(ParsedCommand.Kind.STOP_SPEAKING)
            "nano status", "check nano", "is nano ready", "gemini nano status" ->
                return ParsedCommand(ParsedCommand.Kind.NANO_STATUS)
            "new conversation", "clear chat", "clear conversation" ->
                return ParsedCommand(ParsedCommand.Kind.NEW_CONVERSATION)
            "legacy screen reader", "goodbye screen reader" ->
                return ParsedCommand(ParsedCommand.Kind.SCREEN_READER_REFUSED)
            "wake up", "watson wake up" -> return ParsedCommand(ParsedCommand.Kind.WAKE_UP)
            "app switcher", "recent apps", "show recent apps", "overview", "open app switcher" ->
                return ParsedCommand(ParsedCommand.Kind.APP_SWITCHER)
            "what's the plan", "whats the plan", "what is the plan" ->
                return ParsedCommand(ParsedCommand.Kind.WHATS_THE_PLAN)
            "sandbox", "sandbox mode" -> return ParsedCommand(ParsedCommand.Kind.SANDBOX)
            "back out" -> return ParsedCommand(ParsedCommand.Kind.BACK_OUT)
            "next one" -> return ParsedCommand(ParsedCommand.Kind.NEXT_ONE)
            "skip this" -> return ParsedCommand(ParsedCommand.Kind.SKIP_THIS)
            "stay here" -> return ParsedCommand(ParsedCommand.Kind.STAY_HERE)
            "read again" -> return ParsedCommand(ParsedCommand.Kind.READ_AGAIN)
            "mark it" -> return ParsedCommand(ParsedCommand.Kind.MARK_IT)
            "take me home" -> return ParsedCommand(ParsedCommand.Kind.TAKE_ME_HOME)
            "next page", "next home page" -> return ParsedCommand(ParsedCommand.Kind.NEXT_PAGE)
            "previous page", "previous home page", "last page" ->
                return ParsedCommand(ParsedCommand.Kind.PREVIOUS_PAGE)
            "jump forward", "down five percent", "down 5 percent", "five percent down" ->
                return ParsedCommand(ParsedCommand.Kind.JUMP_FORWARD)
            "jump back", "up five percent", "up 5 percent", "five percent up" ->
                return ParsedCommand(ParsedCommand.Kind.JUMP_BACK)
            "map the page", "what's on this page", "whats on this page", "page map" ->
                return ParsedCommand(ParsedCommand.Kind.MAP_PAGE)
            "jump to content", "jump to the content", "skip to content" ->
                return ParsedCommand(ParsedCommand.Kind.JUMP_TO_CONTENT)
            "fill the form", "fill this form", "fill in the form", "auto fill" ->
                return ParsedCommand(ParsedCommand.Kind.FILL_FORM)
            "confirmed", "confirm" -> return ParsedCommand(ParsedCommand.Kind.CONFIRMED)
            "stop dictating" -> return ParsedCommand(ParsedCommand.Kind.STOP_DICTATING)
            "please go back to the previous text box", "go back to the previous text box",
            "previous text box" -> return ParsedCommand(ParsedCommand.Kind.PREVIOUS_TEXT_BOX)
            "what can you do", "list commands", "familiarise", "familiarize" ->
                return ParsedCommand(ParsedCommand.Kind.LIST_COMMANDS)
            "is tasker installed", "tasker", "detect tasker" ->
                return ParsedCommand(ParsedCommand.Kind.TASKER)
            "launch gemini", "open gemini" -> return ParsedCommand(ParsedCommand.Kind.LAUNCH_GEMINI)
            "launch chatgpt", "open chatgpt" -> return ParsedCommand(ParsedCommand.Kind.LAUNCH_CHATGPT)
            "yes", "yeah", "okay", "ok" -> return ParsedCommand(ParsedCommand.Kind.YES)
            "no" -> return ParsedCommand(ParsedCommand.Kind.NO)
            "submit", "submit the form" -> return ParsedCommand(ParsedCommand.Kind.SUBMIT)
            "acrobat", "acrobat mode" -> return ParsedCommand(ParsedCommand.Kind.ACROBAT)
            "long jump", "high jump", "backwards", "backwards move", "somersault" ->
                return ParsedCommand(ParsedCommand.Kind.ACROBAT_JUMP, text)
            "save this", "save this as a favourite", "save this as a favorite",
            "save this website", "favourite this", "favorite this" ->
                return ParsedCommand(ParsedCommand.Kind.SAVE_FAVOURITE)
            "list favourites", "list favorites", "my favourites", "my favorites", "open favourites" ->
                return ParsedCommand(ParsedCommand.Kind.LIST_FAVOURITES)
            "save this position", "pinpoint this", "bookmark this position", "save my place" ->
                return ParsedCommand(ParsedCommand.Kind.SAVE_POSITION)
            "return to my bookmark", "return to my place", "go back to my place",
            "return without a screen reader" ->
                return ParsedCommand(ParsedCommand.Kind.RETURN_POSITION)
            "save this page", "save this article", "save this website for later" ->
                return ParsedCommand(ParsedCommand.Kind.SAVE_PAGE)
            "im in trouble with an app", "i am in trouble with an app",
            "i'm in trouble with an app", "trouble with this app", "app trouble" ->
                return ParsedCommand(ParsedCommand.Kind.APP_TROUBLE)
            "recommend music", "music recommendation", "suggest music", "play some music" ->
                return ParsedCommand(ParsedCommand.Kind.MUSIC_RECOMMEND)
            "save this list", "save the list" -> return ParsedCommand(ParsedCommand.Kind.SAVE_LIST)
            "read my lists", "saved lists", "my saved lists" ->
                return ParsedCommand(ParsedCommand.Kind.READ_LISTS)
            "take a note", "voice note", "make a note" ->
                return ParsedCommand(ParsedCommand.Kind.TAKE_NOTE)
            "read my notes", "read notes", "voice notes" ->
                return ParsedCommand(ParsedCommand.Kind.READ_NOTES)
            "yesterdays notes", "yesterday's notes", "previous days notes",
            "previous day's notes", "discuss yesterdays notes" ->
                return ParsedCommand(ParsedCommand.Kind.YESTERDAY_NOTES)
            "day journal", "read todays journal", "read today's journal", "todays journal",
            "today's journal", "my journal", "my journey", "the journal", "read my journal",
            "read the journal", "read my journey", "open my journal", "journal" ->
                return ParsedCommand(ParsedCommand.Kind.DAY_JOURNAL)
            "bookmark the day", "bookmark today" -> return ParsedCommand(ParsedCommand.Kind.BOOKMARK_DAY)
            "list voices", "what voices", "change voice" ->
                return ParsedCommand(ParsedCommand.Kind.LIST_VOICES)
            "next voice", "another voice" -> return ParsedCommand(ParsedCommand.Kind.NEXT_VOICE)
            "speak faster" -> return ParsedCommand(ParsedCommand.Kind.SPEECH_FASTER)
            "speak slower" -> return ParsedCommand(ParsedCommand.Kind.SPEECH_SLOWER)
            "what is the volume", "whats the volume", "volume" ->
                return ParsedCommand(ParsedCommand.Kind.VOLUME, "report")
            "raise volume", "louder", "raise watson volume" ->
                return ParsedCommand(ParsedCommand.Kind.VOLUME, "watson up")
            "lower volume", "quieter", "lower watson volume" ->
                return ParsedCommand(ParsedCommand.Kind.VOLUME, "watson down")
            "raise talkback volume" -> return ParsedCommand(ParsedCommand.Kind.VOLUME, "talkback up")
            "lower talkback volume" -> return ParsedCommand(ParsedCommand.Kind.VOLUME, "talkback down")
            "choose this one", "choose this", "this one" ->
                return ParsedCommand(ParsedCommand.Kind.CHOOSE_THIS)
            "save where we were", "save where we are" ->
                return ParsedCommand(ParsedCommand.Kind.SAVE_WHERE_WE_WERE)
            "can we carry on with that research", "carry on with that research",
            "carry on later", "carry on" ->
                return ParsedCommand(ParsedCommand.Kind.CARRY_ON_RESEARCH)
            "ask grok", "use grok", "ring grok" ->
                return ParsedCommand(ParsedCommand.Kind.ASK_GROK)
            "don't ring grok", "dont ring grok", "do not ring grok",
            "don't use grok", "dont use grok", "do not use grok",
            "don't ask grok", "dont ask grok", "do not ask grok",
            "without grok", "no grok" ->
                return ParsedCommand(ParsedCommand.Kind.SKIP_GROK)
            "follow the plan", "follow grok", "do the next step", "next step",
            "follow the instructions" ->
                return ParsedCommand(ParsedCommand.Kind.FOLLOW_PLAN)
            "im lost", "i am lost", "i'm lost", "i dont want to do this right now",
            "i don't want to do this right now", "lost and reroute" ->
                return ParsedCommand(ParsedCommand.Kind.LOST_REROUTE)
            "i like this", "i like that", "this is good" ->
                return ParsedCommand(ParsedCommand.Kind.LIKE_THIS)
            "i dont like this", "i don't like this", "i do not like this",
            "i did not enjoy this", "i didn't enjoy this" ->
                return ParsedCommand(ParsedCommand.Kind.DISLIKE_THIS)
            "shuffle a playlist", "shuffle playlist", "shuffle the playlist" ->
                return ParsedCommand(ParsedCommand.Kind.SHUFFLE_PLAYLIST)
            "play a song", "play song" ->
                return ParsedCommand(ParsedCommand.Kind.MUSIC_RECOMMEND)
            "day track", "track the day", "what happened today" ->
                return ParsedCommand(ParsedCommand.Kind.DAY_TRACK)
            "what did i enjoy", "what did i not enjoy", "enjoyed and not enjoyed" ->
                return ParsedCommand(ParsedCommand.Kind.ENJOYMENT)
            "recommend something", "local recommendation", "what do you recommend" ->
                return ParsedCommand(ParsedCommand.Kind.LOCAL_RECOMMEND)
            "phone habits", "app habits", "why do i keep opening apps" ->
                return ParsedCommand(ParsedCommand.Kind.HABITS)
            "i want to study something", "study something", "exploration mode" ->
                return ParsedCommand(ParsedCommand.Kind.STUDY)
            "move on", "leave this", "i am satisfied", "im satisfied" ->
                return ParsedCommand(ParsedCommand.Kind.MOVE_ON)
            "help me find a way out", "escape this problem", "get me out of this" ->
                return ParsedCommand(ParsedCommand.Kind.ESCAPE)
            "what's this itinerary of today", "whats this itinerary of today",
            "what is this itinerary of today", "today's itinerary" ->
                return ParsedCommand(ParsedCommand.Kind.ITINERARY)
            "stocktaking", "stocktaking summary", "how is the research going" ->
                return ParsedCommand(ParsedCommand.Kind.STOCKTAKE)
            "enable stay nudge", "disable stay nudge", "would you like to stay" ->
                return ParsedCommand(ParsedCommand.Kind.STAY_NUDGE, text)
            "i am confused", "im confused", "i don't understand", "i dont understand" ->
                return ParsedCommand(ParsedCommand.Kind.CONFUSED)
            "next article from the same website", "next article" ->
                return ParsedCommand(ParsedCommand.Kind.NEXT_ARTICLE)
            "recommend me the best video on youtube that matches this",
            "best matching youtube video", "best video" ->
                return ParsedCommand(ParsedCommand.Kind.BEST_VIDEO)
            "look on the internet with my input", "retraining mode" ->
                return ParsedCommand(ParsedCommand.Kind.RETRAIN)
            "load offline model", "offline model" ->
                return ParsedCommand(ParsedCommand.Kind.LOAD_MODEL)
            "collect ideas", "collecting ideas" ->
                return ParsedCommand(ParsedCommand.Kind.COLLECT_IDEAS)
            "chess", "test games", "find test games" ->
                return ParsedCommand(ParsedCommand.Kind.CHESS)
            "continuous mode", "continuous", "quiet mode", "quiet" -> return ParsedCommand(ParsedCommand.Kind.CONTINUOUS_MODE)
            "done", "that's enough", "thats enough", "end the loop", "seal the loop" ->
                return ParsedCommand(ParsedCommand.Kind.LOOP_DONE)
            "make a plan" -> return ParsedCommand(ParsedCommand.Kind.MAKE_PLAN)
            "light research" -> return ParsedCommand(ParsedCommand.Kind.LIGHT_RESEARCH)
            "deep research" -> return ParsedCommand(ParsedCommand.Kind.RESEARCH, "deep research")
            "take a note here", "make a note here", "note here" ->
                return ParsedCommand(ParsedCommand.Kind.TAKE_NOTE, "here")
            "interactive mode", "interactive" -> return ParsedCommand(ParsedCommand.Kind.INTERACTIVE_MODE)
            "i deserve a small break", "small break", "take a break", "i need a break" ->
                return ParsedCommand(ParsedCommand.Kind.SMALL_BREAK)
            "resume research", "back to research", "carry on with the research" ->
                return ParsedCommand(ParsedCommand.Kind.RESUME_AFTER_BREAK)
            "this website was really good", "this site was good", "this website was good",
            "this site was really good" ->
                return ParsedCommand(ParsedCommand.Kind.SITE_FEEDBACK, "good")
            "this website was poor", "this site was poor", "this website was not good",
            "this site was not good" ->
                return ParsedCommand(ParsedCommand.Kind.SITE_FEEDBACK, "poor")
            "talkback is back on", "talkback is on again", "talkback is back" ->
                return ParsedCommand(ParsedCommand.Kind.TALKBACK_BACK)
            "follow this link", "follow the link", "open this link" ->
                return ParsedCommand(ParsedCommand.Kind.FOLLOW_LINK)
            "document map", "map the document", "map this document" ->
                return ParsedCommand(ParsedCommand.Kind.DOCUMENT_MAP)
            "skip this section", "skip ahead", "skip the section" ->
                return ParsedCommand(ParsedCommand.Kind.SKIP_SECTION)
            "voice memo", "take a voice memo", "record a voice memo" ->
                return ParsedCommand(ParsedCommand.Kind.VOICE_MEMO)
            "create a new contact", "new contact", "take me to creating a new contact",
            "creating a new contact" ->
                return ParsedCommand(ParsedCommand.Kind.NEW_CONTACT)
            "help me select text", "select this text", "help selecting text" ->
                return ParsedCommand(ParsedCommand.Kind.SELECT_TEXT)
            "where should i tap", "where do i tap", "advice on where to tap" ->
                return ParsedCommand(ParsedCommand.Kind.TAP_ADVICE)
            "read the link list", "the internal list", "show the links", "read the internal list" ->
                return ParsedCommand(ParsedCommand.Kind.READ_LINK_LIST)
            "scan the chessboard", "chessboard diagram", "walk the diagram", "scan the chess board" ->
                return ParsedCommand(ParsedCommand.Kind.CHESS_DIAGRAM)
            "film list", "my film list", "films for later" ->
                return ParsedCommand(ParsedCommand.Kind.FILM_LIST)
            "song list", "my song list" ->
                return ParsedCommand(ParsedCommand.Kind.SONG_LIST)
            "open it", "go ahead", "open the first one", "continue with that",
            "read it", "read the first one", "start reading" ->
                return ParsedCommand(ParsedCommand.Kind.CONFIRM_ADVICE)
            "read this page", "read what's on screen", "read whats on screen",
            "read what is on screen", "read the page" ->
                return ParsedCommand(ParsedCommand.Kind.READ_SCREEN)
            "keep reading", "continue reading" -> return ParsedCommand(ParsedCommand.Kind.NEXT_ONE)
            "next source", "skip this source" -> return ParsedCommand(ParsedCommand.Kind.NEXT_SOURCE)
            "stop reading", "pause reading", "pause" -> return ParsedCommand(ParsedCommand.Kind.PAUSE_READING)
            "capture", "got it", "collect that", "next ai", "next AI" ->
                return ParsedCommand(ParsedCommand.Kind.MULTI_AI_CAPTURE)
            "compare them", "compare the ais", "compare the answers" ->
                return ParsedCommand(ParsedCommand.Kind.MULTI_AI_COMPARE)
            "shuffle", "shuffle answers", "shuffle the answers", "next answer" ->
                return ParsedCommand(ParsedCommand.Kind.MULTI_AI_SHUFFLE)
            "academic directory", "youtube directory", "source directory", "source directories",
            "directory search" ->
                return ParsedCommand(ParsedCommand.Kind.SOURCE_DIRECTORY, text)
            "where was i", "where was I" -> return ParsedCommand(ParsedCommand.Kind.WHERE_WAS_I)
            "research trail", "where have we been" ->
                return ParsedCommand(ParsedCommand.Kind.RESEARCH_TRAIL)
            "save this research point" ->
                return ParsedCommand(ParsedCommand.Kind.SAVE_RESEARCH_POINT)
            "daily rules", "rules for today" ->
                return ParsedCommand(ParsedCommand.Kind.DAILY_RULES)
            "news mode", "read the news", "newsreader" ->
                return ParsedCommand(ParsedCommand.Kind.NEWS_MODE)
            "open downloads", "saved downloads" ->
                return ParsedCommand(ParsedCommand.Kind.OPEN_DOWNLOADS)
            "build a screen reader", "full screen reader" ->
                return ParsedCommand(ParsedCommand.Kind.SCREEN_READER_REFUSED)
            "where do things stand", "where things stand", "what did we do today",
            "today's conversation", "todays conversation", "day context",
            "recall today", "recall the day", "where are we" ->
                return ParsedCommand(ParsedCommand.Kind.RECALL_DAY)
            "this week", "recall this week", "what did we do this week" ->
                return ParsedCommand(ParsedCommand.Kind.RECALL_WEEK)
            "saved lists", "my saved lists", "read my lists" ->
                return ParsedCommand(ParsedCommand.Kind.READ_LISTS)
        }

        if (text.startsWith("add this song") || text.startsWith("add song ")) {
            return ParsedCommand(ParsedCommand.Kind.ADD_SONG, text.substringAfter("song").trim())
        }
        if (text.startsWith("add this film") || text.startsWith("add film ") || text.startsWith("add this movie")) {
            return ParsedCommand(ParsedCommand.Kind.ADD_FILM, text.substringAfter("film").substringAfter("movie").trim())
        }
        if (text.startsWith("follow this link ") || text.startsWith("follow the link ")) {
            return ParsedCommand(ParsedCommand.Kind.FOLLOW_LINK, text.substringAfter("link ").trim())
        }
        if (text.startsWith("home page ")) {
            return ParsedCommand(ParsedCommand.Kind.HOME_PAGE, text.removePrefix("home page ").trim())
        }
        if (text.startsWith("go to home page ")) {
            return ParsedCommand(ParsedCommand.Kind.HOME_PAGE, text.removePrefix("go to home page ").trim())
        }

        val youtube = uk.pixelinteractor.app.youtube.YouTubeLinks
        if (youtube.looksLikeHistoryOrLibrary(text) && (text.contains("youtube") || text.contains("watch"))) {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_REFUSED)
        }
        youtube.extractSearchQuery(text)?.let {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_SEARCH, it)
        }
        if (text.contains("youtube.com") || text.contains("youtu.be") || text.startsWith("play ")) {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_LINK, raw.trim())
        }
        if (text == "search youtube" || text == "play" || text == "open youtube") {
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_SEARCH, "")
        }
        if (uk.pixelinteractor.app.research.RequestCleaner.mentionsYoutube(text) &&
            text !in setOf("back to youtube", "back to the video", "resume video")
        ) {
            val topic = uk.pixelinteractor.app.research.RequestCleaner.youtubeTopic(text)
            return ParsedCommand(ParsedCommand.Kind.YOUTUBE_SEARCH, topic)
        }
        if (text.startsWith("shuffle ")) {
            return ParsedCommand(ParsedCommand.Kind.SHUFFLE_PLAYLIST, text.removePrefix("shuffle ").trim())
        }
        if (text.startsWith("i want to study ") || text.startsWith("study ")) {
            return ParsedCommand(ParsedCommand.Kind.STUDY, text.substringAfter("study ").trim())
        }
        if (text.startsWith("switch to ") || text.startsWith("now ") && text.contains("documentar")) {
            return ParsedCommand(ParsedCommand.Kind.TANGENT, text.substringAfter(" ").trim())
        }
        if (text == "chess" || text.startsWith("play chess") || text.startsWith("chess ") ||
            text.contains("pgn") || text.contains("test game") || text.contains("chess diagram")
        ) {
            return ParsedCommand(ParsedCommand.Kind.CHESS, text)
        }
        if (text.startsWith("look on the internet with my input")) {
            return ParsedCommand(ParsedCommand.Kind.RETRAIN, text)
        }

        if (text.startsWith("bookmark this in ") || text.startsWith("save this in ") ||
            text.startsWith("favourite this in ") || text.startsWith("favorite this in ")
        ) {
            val category = text.substringAfter(" in ").trim()
            return ParsedCommand(ParsedCommand.Kind.BOOKMARK_CATEGORY, category)
        }
        if (text.startsWith("open bookmarks in ") || text.startsWith("list bookmarks in ") ||
            text.startsWith("favourites in ") || text.startsWith("favorites in ")
        ) {
            return ParsedCommand(ParsedCommand.Kind.LIST_FAVOURITES, text.substringAfter(" in ").trim())
        }
        if (text.startsWith("open favourite ") || text.startsWith("open favorite ")) {
            return ParsedCommand(ParsedCommand.Kind.OPEN_FAVOURITE, text.substringAfter(" ").substringAfter(" ").trim())
        }
        if (text.startsWith("use voice ") || text.startsWith("change voice to ")) {
            return ParsedCommand(ParsedCommand.Kind.CHOOSE_VOICE, text.substringAfter("voice ").trim())
        }
        if (text.startsWith("i like ") && !text.startsWith("i like this") && !text.startsWith("i like that")) {
            return ParsedCommand(ParsedCommand.Kind.MUSIC_LIKE, text.removePrefix("i like ").trim())
        }
        if (text.startsWith("i dont like ") || text.startsWith("i don't like ") || text.startsWith("i do not like ")) {
            val phrase = text.removePrefix("i dont like ").removePrefix("i don't like ").removePrefix("i do not like ").trim()
            return ParsedCommand(ParsedCommand.Kind.MUSIC_DISLIKE, phrase)
        }
        if (text.startsWith("recommend music ") || text.startsWith("suggest music ")) {
            return ParsedCommand(ParsedCommand.Kind.MUSIC_RECOMMEND, text.substringAfter("music ").trim())
        }
        if (text.startsWith("take a note here ") || text.startsWith("make a note here ") || text.startsWith("note here ")) {
            val note = text.substringAfter("here").trim()
            return ParsedCommand(ParsedCommand.Kind.TAKE_NOTE, if (note.isBlank()) "here" else "here $note")
        }
        if (text.startsWith("take a note ") || text.startsWith("note that ") || text.startsWith("remember this note ")) {
            val note = text.removePrefix("take a note ").removePrefix("note that ").removePrefix("remember this note ").trim()
            return ParsedCommand(ParsedCommand.Kind.TAKE_NOTE, note)
        }
        if (text.startsWith("make a plan ") || text.startsWith("deep research ") || text.startsWith("light research ") ||
            text.startsWith("music search ") || text.startsWith("switch to ") && (text.contains("jazz") || text.contains("classical") || text.contains("genre") || text.contains("music"))
        ) {
            return ParsedCommand(ParsedCommand.Kind.RESEARCH, text)
        }
        if (uk.pixelinteractor.app.research.ResearchPhrases.looksLikeListRecall(text)) {
            return ParsedCommand(ParsedCommand.Kind.RECALL_LIST, text)
        }
        if (uk.pixelinteractor.app.research.ResearchPhrases.looksLikeProjectRecall(text)) {
            return ParsedCommand(ParsedCommand.Kind.RECALL_PROJECT, text)
        }
        if (uk.pixelinteractor.app.research.ResearchPhrases.looksLikeWeekRecall(text)) {
            return ParsedCommand(ParsedCommand.Kind.RECALL_WEEK, text)
        }
        if (uk.pixelinteractor.app.research.ResearchPhrases.looksLikeDayRecall(text)) {
            return ParsedCommand(ParsedCommand.Kind.RECALL_DAY, text)
        }
        if (uk.pixelinteractor.app.research.GrokGate.refuses(text)) {
            val rest = text
                .replace("don't ring grok", "")
                .replace("dont ring grok", "")
                .replace("do not ring grok", "")
                .replace("don't use grok", "")
                .replace("dont use grok", "")
                .replace("do not use grok", "")
                .replace("don't ask grok", "")
                .replace("dont ask grok", "")
                .replace("do not ask grok", "")
                .replace("without grok", "")
                .replace("no grok", "")
                .trim()
            if (rest.isBlank()) return ParsedCommand(ParsedCommand.Kind.SKIP_GROK)
            if (uk.pixelinteractor.app.research.ConversationRoute.isExplicitResearch(rest)) {
                return ParsedCommand(ParsedCommand.Kind.RESEARCH, rest)
            }
        }
        if (text.startsWith("ask grok ") || text.startsWith("use grok ") || text.startsWith("ring grok ")) {
            return ParsedCommand(ParsedCommand.Kind.ASK_GROK, text.substringAfter("grok ").trim())
        }
        if (text.startsWith("follow the plan ") || text.startsWith("follow grok ")) {
            return ParsedCommand(ParsedCommand.Kind.FOLLOW_PLAN, text.substringAfter(" ").trim())
        }
        if (text.startsWith("start multi-ai research on ") || text.startsWith("start multi ai research on ") ||
            text.startsWith("ask the ais about ") || text.startsWith("ask the ai about ")
        ) {
            val topic = if (text.contains(" about ")) text.substringAfter(" about ").trim() else text.substringAfter(" on ").trim()
            return ParsedCommand(ParsedCommand.Kind.MULTI_AI_START, topic.ifBlank { text })
        }
        if (text.startsWith("use ") && (text.contains("claude") || text.contains("chatgpt") || text.contains("grok") || text.contains("perplexity") || text.contains("gemini")) ||
            text.startsWith("skip ") && (text.contains("claude") || text.contains("chatgpt") || text.contains("grok") || text.contains("perplexity") || text.contains("gemini")) ||
            text.startsWith("use 3") || text.startsWith("use 4") || text.startsWith("use 5")
        ) {
            return ParsedCommand(ParsedCommand.Kind.MULTI_AI_CONFIG, text)
        }
        if (text.startsWith("research ") || text.startsWith("shortlist ") || text.startsWith("judge ")) {
            return ParsedCommand(ParsedCommand.Kind.RESEARCH, text.substringAfter(" ").trim())
        }
        uk.pixelinteractor.app.research.NamedSites.match(text)?.let { site ->
            return ParsedCommand(ParsedCommand.Kind.OPEN_SITE, site.name)
        }
        if (text.startsWith("carry on with ") || text.startsWith("continue ")) {
            return ParsedCommand(ParsedCommand.Kind.CARRY_ON_RESEARCH, text.substringAfter(" ").trim())
        }
        if (text.startsWith("daily rules ") || text.startsWith("todays rules ") || text.startsWith("today's rules ")) {
            return ParsedCommand(ParsedCommand.Kind.DAILY_RULES, text.substringAfter("rules ").trim())
        }
        if (text.startsWith("launch ") || text.startsWith("start app ")) {
            return ParsedCommand(ParsedCommand.Kind.LAUNCH_APP, text.substringAfter(" ").trim())
        }
        if (text.startsWith("find file ") || text.startsWith("find the file ") || text.startsWith("open file ")) {
            return ParsedCommand(ParsedCommand.Kind.FIND_FILE, text.substringAfter("file ").trim())
        }
        if (text.startsWith("download ") || text.startsWith("save the page at ")) {
            return ParsedCommand(ParsedCommand.Kind.DOWNLOAD_PAGE, raw.trim())
        }
        if (text.contains("lost") && (text.contains("plan") || text.contains("somewhere else") || text.contains("reroute"))) {
            return ParsedCommand(ParsedCommand.Kind.LOST_REROUTE, text)
        }

        if (text.startsWith("tap ") || text.startsWith("open ") || text.startsWith("click ")) {
            val name = text.substringAfter(' ').trim()
            if (name.isNotEmpty()) return ParsedCommand(ParsedCommand.Kind.TAP, name)
        }
        if (text.contains("read this page") || text.contains("read what's on screen") ||
            text.contains("read whats on screen") || text.contains("read what is on screen")
        ) {
            return ParsedCommand(ParsedCommand.Kind.READ_SCREEN)
        }
        if (text.startsWith("what did ") && text.contains(" say")) {
            return ParsedCommand(ParsedCommand.Kind.MULTI_AI_WHAT, text)
        }
        if (text.startsWith("read only ") || text.startsWith("read ")) {
            val topic = text.removePrefix("read only ").removePrefix("read ").trim()
            if (topic.isNotEmpty() && topic != "again") {
                return ParsedCommand(ParsedCommand.Kind.READ_ONLY, topic)
            }
        }
        if (text.startsWith("go back to ") && text.contains("box")) {
            return ParsedCommand(ParsedCommand.Kind.NAMED_TEXT_BOX, text.removePrefix("go back to ").trim())
        }
        if (text.startsWith("replace ")) {
            return ParsedCommand(ParsedCommand.Kind.REPLACE_WORD, text.removePrefix("replace ").trim())
        }
        if (text.startsWith("remember ")) {
            return ParsedCommand(ParsedCommand.Kind.REMEMBER, text.removePrefix("remember ").trim())
        }

        return ParsedCommand(ParsedCommand.Kind.UNKNOWN, text)
    }

    private fun youtubeLectureTopic(text: String): String? {
        val patterns = listOf(
            Regex("""^find a lecture on youtube(?: about (.+))?$"""),
            Regex("""^youtube lecture(?: about)?(?: this)?(?: (.+))?$"""),
            Regex("""^hand off to youtube(?: for (.+))?$"""),
            Regex("""^listen to a lecture on youtube(?: about (.+))?$"""),
            Regex("""^go to youtube$"""),
            Regex("""^youtube lecture about this$""")
        )
        for (pattern in patterns) {
            val match = pattern.find(text) ?: continue
            return match.groupValues.getOrNull(1).orEmpty().trim()
        }
        if (text == "youtube lecture about this" || text == "find a lecture on youtube" || text == "go to youtube") {
            return ""
        }
        return null
    }
}
