package uk.pixelinteractor.app.research

import uk.pixelinteractor.app.nav.ParsedCommand

object RequestTier {
    private val simpleKinds = setOf(
        ParsedCommand.Kind.YOUTUBE_SEARCH,
        ParsedCommand.Kind.YOUTUBE_LINK,
        ParsedCommand.Kind.VOLUME,
        ParsedCommand.Kind.MUSIC_RECOMMEND,
        ParsedCommand.Kind.SHUFFLE_PLAYLIST,
        ParsedCommand.Kind.DOWNLOAD_PAGE,
        ParsedCommand.Kind.APP_SWITCHER,
        ParsedCommand.Kind.BACK_OUT,
        ParsedCommand.Kind.NEXT_ONE,
        ParsedCommand.Kind.TAKE_ME_HOME,
        ParsedCommand.Kind.JUMP_FORWARD,
        ParsedCommand.Kind.JUMP_BACK,
        ParsedCommand.Kind.SAVE_FAVOURITE,
        ParsedCommand.Kind.TAKE_NOTE,
        ParsedCommand.Kind.DAY_JOURNAL,
        ParsedCommand.Kind.LIKE_THIS,
        ParsedCommand.Kind.DISLIKE_THIS
    )

    fun isSimple(kind: ParsedCommand.Kind, text: String): Boolean {
        if (kind in simpleKinds) return true
        val value = text.lowercase()
        val simpleCues = listOf("play a song", "play song", "shuffle", "change volume", "raise volume", "lower volume")
        return simpleCues.any { value.contains(it) } && kind != ParsedCommand.Kind.RESEARCH
    }

    fun isComplex(kind: ParsedCommand.Kind, text: String): Boolean {
        if (isSimple(kind, text)) return false
        if (kind == ParsedCommand.Kind.RESEARCH || kind == ParsedCommand.Kind.APP_TROUBLE ||
            kind == ParsedCommand.Kind.LOST_REROUTE || kind == ParsedCommand.Kind.ASK_GROK
        ) return true
        return ResearchPhrases.looksLikeResearch(text) ||
            text.contains("not working") ||
            text.contains("internet")
    }

    fun shouldRingGrok(kind: ParsedCommand.Kind, text: String, skip: Boolean, force: Boolean): Boolean {
        if (force || GrokGate.asksAgain(text)) return true
        if (skip || GrokGate.refuses(text)) return false
        return isComplex(kind, text)
    }
}
