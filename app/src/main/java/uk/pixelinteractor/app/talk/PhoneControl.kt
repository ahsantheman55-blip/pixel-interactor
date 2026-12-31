package uk.pixelinteractor.app.talk

import uk.pixelinteractor.app.research.ControlBook
import uk.pixelinteractor.app.scout.PlaylistName

object PhoneControl {
    data class Tap(
        val entry: ControlBook.Entry?,
        val spokenNumber: Int?,
        val missing: Boolean,
        val reason: String = ""
    )

    fun tapTarget(listing: ControlBook.Listing, command: String, cursor: Int = 0): Tap {
        val lower = command.lowercase().trim()
        val name = lower.removePrefix("tap").trim()
        val number = PlaylistName.number(name.ifBlank { if (lower == "tap") "" else lower })
        val held = when {
            number != null -> ControlBook.byNumber(listing, number)
            name.isBlank() || lower == "tap" -> listing.entries.getOrNull(cursor)
            else -> ControlBook.byName(listing, name)
        }
        if (held == null) {
            return Tap(null, number, true, if (number != null) "There is no control $number on the list I read." else "I'm not sure.")
        }
        return Tap(held, held.number, false)
    }

    fun confirmSame(listing: ControlBook.Listing, current: List<ControlBook.Entry>, command: String, cursor: Int = 0): Tap {
        val first = tapTarget(listing, command, cursor)
        val held = first.entry ?: return first
        if (held.gone) {
            return Tap(null, held.number, true, "Control ${held.number}, ${held.name}, is gone. I will not tap something else.")
        }
        if (!held.enabled) {
            return Tap(null, held.number, true, "${held.name} is disabled.")
        }
        val found = ControlBook.refind(held, current)
            ?: return Tap(null, held.number, true, "I cannot find control ${held.number}, ${held.name}, any more. I will not tap something else.")
        if (!found.enabled) return Tap(null, held.number, true, "${held.name} is disabled.")
        return Tap(found, held.number, false)
    }
}
