package uk.pixelinteractor.app.talk

object RelayPlan {
    data class Watch(
        val announce: Boolean,
        val giveUp: Boolean,
        val spoken: String = ""
    )

    fun isKeyboard(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower.contains("inputmethod") || lower.contains("keyboard") || lower.endsWith(".ime") ||
            lower.contains("honeyboard") || lower.contains("swiftkey")
    }

    fun frontPackage(activeWindow: String, eventPackage: String): String {
        if (activeWindow.isNotBlank() && !isKeyboard(activeWindow)) return activeWindow
        if (eventPackage.isNotBlank() && !isKeyboard(eventPackage)) return eventPackage
        return activeWindow.ifBlank { eventPackage }
    }

    fun stillInApp(front: String, target: String): Boolean =
        front == target || isKeyboard(front)

    fun watch(
        visible: String,
        previous: String,
        prompt: String,
        baseline: String,
        stable: Int,
        attempts: Int,
        stillFront: Boolean
    ): Watch {
        if (!stillFront) return Watch(false, false)
        if (attempts >= 24) {
            return Watch(false, true, "I have not seen a settled answer yet. Say bring this back if it is ready.")
        }
        if (stable >= 2 && AnswerCapture.settled(visible, previous, prompt, baseline)) {
            return Watch(true, false, "The answer is ready. Say bring this back.")
        }
        return Watch(false, false)
    }

    fun chooseAnswer(
        clipboard: String,
        visible: String,
        lastReply: String,
        prompt: String,
        clipboardBefore: String
    ): String? {
        listOf(clipboard, lastReply, visible).forEach { candidate ->
            AnswerCapture.usable(candidate, prompt, clipboardBefore)?.let { return it }
        }
        return null
    }

    fun copyIndex(labels: List<String>): Int {
        val preferred = labels.indexOfLast { label ->
            val lower = label.lowercase()
            lower.contains("copy response") || lower.contains("copy answer") || lower.contains("copy reply")
        }
        if (preferred >= 0) return preferred
        return labels.indexOfLast { label ->
            val lower = label.lowercase()
            lower.contains("copy") && !lower.contains("copy code") && !lower.contains("copyright")
        }
    }

    fun sendLabel(label: String): Boolean {
        val lower = label.lowercase()
        return lower.contains("send") || lower.contains("submit")
    }
}
