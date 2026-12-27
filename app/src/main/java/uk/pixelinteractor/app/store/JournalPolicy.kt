package uk.pixelinteractor.app.store

object JournalPolicy {
    private val deliberateKinds = setOf("note", "bookmark", "saved", "research-point", "journal", "ideas", "rules")

    fun deliberate(kind: String): Boolean = kind in deliberateKinds
}
