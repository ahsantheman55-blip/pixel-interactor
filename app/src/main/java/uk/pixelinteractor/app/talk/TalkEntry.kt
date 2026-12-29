package uk.pixelinteractor.app.talk

import uk.pixelinteractor.app.research.CommandMatch
import uk.pixelinteractor.app.scout.LoopClean
import uk.pixelinteractor.app.scout.LoopDictation
import uk.pixelinteractor.app.scout.LoopEntry
import uk.pixelinteractor.app.scout.LoopPunct
import uk.pixelinteractor.app.talk.TalkCommands

object TalkEntry {
    data class Prepared(
        val raw: String,
        val rewritten: String,
        val cleaned: String
    )

    data class Trace(
        val phrase: String,
        val cleaned: String,
        val owner: String,
        val handled094: Boolean,
        val speak: String,
        val dragonAccepted: Boolean,
        val commandKind: String
    )

    fun prepare(raw: String): Prepared {
        val unwrapped = CommandMatch.unwrap(raw.trim())
        val rewritten = AskRoute.rewriteIfAsk(unwrapped)
        val cleaned = LoopClean.clean(rewritten)
        return Prepared(raw.trim(), rewritten, cleaned)
    }

    fun stateOf(extra: Watson094): SpokenRoute.State =
        SpokenRoute.State(extra.phoneMode, extra.resourceMode, extra.curation, extra.askCollecting)

    fun hear094(extra: Watson094, raw: String): Watson094.Reply {
        val prepared = prepare(raw)
        SpokenRoute.decide(prepared.cleaned.ifBlank { prepared.raw }, stateOf(extra))
        return extra.hear(prepared.cleaned.ifBlank { prepared.rewritten })
    }

    fun trace(extra: Watson094, phrase: String, loop: LoopDictation = LoopDictation()): Trace {
        val prepared = prepare(phrase)
        val decision = SpokenRoute.decide(prepared.cleaned.ifBlank { phrase }, stateOf(extra))
        val reply = extra.hear(prepared.cleaned.ifBlank { prepared.rewritten })
        val dragon = LoopEntry.spoken(loop, prepared.rewritten)
        val kind = TalkCommands.parse(prepared.cleaned).kind.name
        return Trace(
            phrase = phrase,
            cleaned = prepared.cleaned,
            owner = decision.owner,
            handled094 = reply.handled,
            speak = reply.speak,
            dragonAccepted = dragon.accepted,
            commandKind = kind
        )
    }
}
