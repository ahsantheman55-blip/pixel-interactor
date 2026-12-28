package uk.pixelinteractor.app.nav

import uk.pixelinteractor.app.research.RequestCleaner

/**
 * Real listen entry used by Navigator.onHeard and PhaseTwo routing.
 * Tests call this rather than HeardRoute.decide alone.
 */
object HeardEntry {
    fun clean(raw: String): String = RequestCleaner.cleanUtterance(raw).ifBlank { raw }

    fun route(raw: String, state: HeardRoute.State = HeardRoute.State()): HeardRoute.Decision {
        return HeardRoute.decide(clean(raw), state)
    }
}
