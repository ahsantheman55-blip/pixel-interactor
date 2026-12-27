package uk.pixelinteractor.app.nav

object ModeGate {
    fun isContinuous(mode: String): Boolean =
        mode.equals("continuous", ignoreCase = true) || mode.equals("quiet", ignoreCase = true)

    fun acting(kind: ParsedCommand.Kind): Boolean {
        return kind in setOf(
            ParsedCommand.Kind.APP_SWITCHER,
            ParsedCommand.Kind.LAUNCH_APP,
            ParsedCommand.Kind.LAUNCH_GEMINI,
            ParsedCommand.Kind.LAUNCH_CHATGPT,
            ParsedCommand.Kind.ACROBAT,
            ParsedCommand.Kind.ACROBAT_JUMP,
            ParsedCommand.Kind.TAP,
            ParsedCommand.Kind.RESEARCH,
            ParsedCommand.Kind.STUDY,
            ParsedCommand.Kind.YOUTUBE_SEARCH,
            ParsedCommand.Kind.YOUTUBE_LINK,
            ParsedCommand.Kind.NEW_CONTACT,
            ParsedCommand.Kind.SELECT_TEXT,
            ParsedCommand.Kind.TAKE_NOTE,
            ParsedCommand.Kind.VOICE_MEMO,
            ParsedCommand.Kind.FOLLOW_LINK,
            ParsedCommand.Kind.TALKBACK_BACK,
            ParsedCommand.Kind.FILL_FORM,
            ParsedCommand.Kind.BACK_OUT,
            ParsedCommand.Kind.TAKE_ME_HOME,
            ParsedCommand.Kind.CHOOSE_THIS
        )
    }
}
