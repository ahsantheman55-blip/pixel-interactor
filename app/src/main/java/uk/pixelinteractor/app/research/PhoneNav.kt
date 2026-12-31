package uk.pixelinteractor.app.research

object PhoneNav {
    data class Control(
        val label: String,
        val kind: String,
        val state: String,
        val index: Int,
        val total: Int,
        val place: String,
        val password: Boolean
    )

    fun narrate(control: Control): String {
        if (control.password) return "Password field. I will not read or store it."
        val state = if (control.state.isBlank()) "" else ", ${control.state}"
        return "${control.label.ifBlank { "Unlabelled control" }}, ${control.kind}$state, ${control.index} of ${control.total}, ${control.place}."
    }

    fun place(left: Int, top: Int, width: Int, height: Int): String {
        val x = if (left < width / 3) "left" else if (left > width * 2 / 3) "right" else "middle"
        val y = if (top < height / 3) "top" else if (top > height * 2 / 3) "bottom" else "centre"
        return "near the $y $x"
    }

    fun needsConfirm(action: String): Boolean {
        val lower = action.lowercase()
        return listOf("delete", "send", "install", "pay", "purchase").any { lower.contains(it) }
    }

    fun kindOf(className: String, editable: Boolean, clickable: Boolean): String = when {
        editable -> "text box"
        className.contains("Button", true) -> "button"
        className.contains("Check", true) -> "tick box"
        clickable -> "control"
        else -> "item"
    }
}
