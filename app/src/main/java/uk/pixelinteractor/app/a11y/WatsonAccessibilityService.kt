package uk.pixelinteractor.app.a11y

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import uk.pixelinteractor.app.profile.FieldMatcher
import uk.pixelinteractor.app.profile.KnownDetails

class WatsonAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var instance: WatsonAccessibilityService? = null
            private set
    }

    var foregroundPackage: String = ""
        private set
    var lastFocusedEditable: AccessibilityNodeInfo? = null
        private set
    var onEditableFocused: ((String, Boolean) -> Unit)? = null
    private var lastPromptedLabel: String = ""
    private val editHistory = mutableListOf<EditVisit>()
    var stayHere: Boolean = false
    var documentPercent: Int = 0
        private set
    var linkIndex: Int = 0

    data class EditVisit(val label: String, val bounds: Rect)

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        event.packageName?.toString()?.let { foregroundPackage = it }
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
            val source = event.source ?: return
            if (source.isEditable || source.className?.contains("EditText") == true) {
                lastFocusedEditable = source
                val bounds = Rect()
                source.getBoundsInScreen(bounds)
                val label = NodeWalker.labelOf(source).ifBlank { "text box" }
                if (editHistory.lastOrNull()?.label != label) {
                    editHistory += EditVisit(label, bounds)
                    if (editHistory.size > 20) editHistory.removeAt(0)
                }
                val password = source.isPassword
                if (!password && label != lastPromptedLabel) {
                    lastPromptedLabel = label
                    onEditableFocused?.invoke(label, false)
                }
            }
        }
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val max = event.maxScrollY
            val y = event.scrollY
            if (max > 0 && y >= 0) {
                documentPercent = ((y * 100f) / max).toInt().coerceIn(0, 100)
            }
        }
    }

    fun root(): AccessibilityNodeInfo? = rootInActiveWindow

    fun nodes(): List<ScreenNode> = NodeWalker.walk(root())

    fun performGlobal(action: Int): Boolean = performGlobalAction(action)

    fun goBack(): Boolean {
        if (stayHere) return false
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun goHome(): Boolean {
        if (stayHere) return false
        return performGlobalAction(GLOBAL_ACTION_HOME)
    }

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun swipeHome(next: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val y = metrics.heightPixels * 0.55f
        val startX = if (next) metrics.widthPixels * 0.82f else metrics.widthPixels * 0.18f
        val endX = if (next) metrics.widthPixels * 0.18f else metrics.widthPixels * 0.82f
        return swipe(startX, y, endX, y, 280)
    }

    fun jumpPercent(forward: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val travel = metrics.heightPixels * 0.05f
        val x = metrics.widthPixels * 0.5f
        val mid = metrics.heightPixels * 0.55f
        val startY = if (forward) mid + travel else mid - travel
        val endY = if (forward) mid - travel else mid + travel
        val gestured = swipe(x, startY, x, endY, 220)
        documentPercent = (documentPercent + if (forward) 5 else -5).coerceIn(0, 100)
        val scrollable = nodes().firstOrNull { it.node.isScrollable }?.node
        if (scrollable != null) {
            val action = if (forward) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            scrollable.performAction(action)
        }
        return gestured
    }

    fun tapNamed(name: String, omitLinkWord: Boolean): String {
        val match = NodeWalker.bestMatch(nodes(), name) { it.clickable || it.editable || it.label.isNotBlank() }
            ?: return "I cannot find $name on this screen. The other app has to expose that control."
        val target = NodeWalker.clickableSelfOrParent(match.node) ?: match.node
        val clicked = target.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
            target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return if (clicked) {
            if (omitLinkWord) "Opening ${match.label}." else "Opening ${match.label}."
        } else {
            "The other app did not accept the tap on ${match.label}."
        }
    }

    fun mapPage(sandbox: Boolean): String {
        val all = nodes()
        if (all.isEmpty()) {
            return "I cannot read this screen. Turn on Watson navigator in accessibility settings, and the other app must expose its controls."
        }
        val headings = all.filter { it.heading }.map { it.label }.filter { it.isNotBlank() }.distinct().take(6)
        val links = all.filter { it.clickable && it.label.isNotBlank() && !it.editable }
            .map { spokenControl(it.label, sandbox) }
            .distinct()
            .take(8)
        val fields = all.filter { it.editable }.map { if (it.password) "a password box" else it.label.ifBlank { "a text box" } }.take(6)
        val parts = mutableListOf<String>()
        parts += "This looks like ${foregroundPackage.ifBlank { "the current app" }}."
        if (headings.isNotEmpty()) parts += "Headings: ${headings.joinToString("; ")}."
        if (links.isNotEmpty()) parts += "I can try these: ${links.joinToString("; ")}."
        if (fields.isNotEmpty()) parts += "Text boxes: ${fields.joinToString("; ")}."
        if (headings.isEmpty() && links.isEmpty() && fields.isEmpty()) {
            parts += "I can see labels, but no clear headings or controls."
        }
        return parts.joinToString(" ")
    }

    fun jumpToContent(): String {
        val all = nodes()
        val skip = NodeWalker.bestMatch(all, "skip to content")
            ?: NodeWalker.bestMatch(all, "skip to main")
        if (skip != null) {
            val target = NodeWalker.clickableSelfOrParent(skip.node) ?: skip.node
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            return "Jumping to the content."
        }
        val heading = all.firstOrNull { it.heading && it.label.length > 3 }
            ?: all.firstOrNull { it.label.length > 40 && !it.clickable }
        if (heading != null) {
            heading.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
            heading.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            return "Moved to ${heading.label.take(80)}."
        }
        return "I could not find a content start on this screen."
    }

    fun readOnly(topic: String): String {
        val hits = nodes().map { it.label }.filter { it.contains(topic, ignoreCase = true) }.distinct()
        if (hits.isEmpty()) return "I cannot find $topic on this screen."
        return hits.take(4).joinToString(". ")
    }

    fun nextLinkOrField(sandbox: Boolean): String {
        val links = nodes().filter { it.clickable && it.label.isNotBlank() }
        if (links.isEmpty()) return "There is no next control that I can see."
        linkIndex = (linkIndex + 1).coerceAtMost(links.lastIndex)
        val item = links[linkIndex]
        item.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        return spokenControl(item.label, sandbox)
    }

    fun fillKnownFields(details: KnownDetails): FillResult {
        val all = nodes()
        val agreement = all.firstOrNull { FieldMatcher.isAgreement(it.label) }
        if (agreement != null && all.any { it.checkable && FieldMatcher.isAgreement(it.label) && !it.node.isChecked }) {
            return FillResult(0, agreement.label, reachedTerms = true, passwordSeen = false)
        }
        var filled = 0
        var passwordSeen = false
        for (field in all.filter { it.editable }) {
            if (field.password) {
                passwordSeen = true
                continue
            }
            val value = details.valueForField(field.label) ?: continue
            if (setText(field.node, value)) filled++
        }
        val laterAgreement = nodes().firstOrNull { FieldMatcher.isAgreement(it.label) }
        return FillResult(filled, laterAgreement?.label, reachedTerms = laterAgreement != null, passwordSeen = passwordSeen)
    }

    fun typeIntoFocused(text: String): Boolean {
        val target = lastFocusedEditable ?: nodes().firstOrNull { it.editable && !it.password }?.node ?: return false
        if (target.isPassword) return false
        return setText(target, text)
    }

    fun advanceField(): String {
        val fields = nodes().filter { it.editable && !it.password }
        if (fields.isEmpty()) return "There is no next text box that I can see."
        val current = lastFocusedEditable
        val index = fields.indexOfFirst { current != null && it.node == current }
        val next = fields.getOrNull(if (index >= 0) index + 1 else 0) ?: return "That was the last text box I can see."
        next.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        next.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        lastFocusedEditable = next.node
        return "Next text box, ${next.label.ifBlank { "unlabelled" }}."
    }

    fun focusPreviousBox(): String? {
        if (editHistory.size < 2 && lastFocusedEditable == null) return null
        val previous = if (editHistory.size >= 2) editHistory[editHistory.size - 2] else editHistory.lastOrNull()
        val label = previous?.label ?: NodeWalker.labelOf(lastFocusedEditable ?: return null)
        val match = NodeWalker.bestMatch(nodes(), label) { it.editable }
            ?: nodes().firstOrNull { it.editable && it.label == label }
        if (match == null) return null
        val focused = match.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        match.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        lastFocusedEditable = match.node
        return if (focused || match.editable) label else null
    }

    fun focusNamedBox(name: String): String? {
        val match = NodeWalker.bestMatch(nodes(), name) { it.editable } ?: return null
        match.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        lastFocusedEditable = match.node
        return match.label
    }

    fun replaceWord(spec: String): Boolean {
        val target = lastFocusedEditable ?: return false
        if (target.isPassword) return false
        val current = target.text?.toString().orEmpty()
        val parts = spec.split(" with ", limit = 2)
        val updated = if (parts.size == 2) {
            if (!current.contains(parts[0], ignoreCase = true)) return false
            current.replace(parts[0], parts[1], ignoreCase = true)
        } else {
            spec
        }
        return setText(target, updated)
    }

    fun clickSubmitIfSafe(): Boolean {
        val buttons = nodes().filter { it.clickable && FieldMatcher.isSubmitButton(it.label) }
        val terms = nodes().any { FieldMatcher.isTermsYesButton(it.label) }
        if (buttons.isEmpty()) return false
        if (terms && nodes().any { it.checkable && FieldMatcher.isAgreement(it.label) && !it.node.isChecked }) {
            return false
        }
        val button = buttons.first()
        return button.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun refuseTermsClick(): Boolean {
        return nodes().any { FieldMatcher.isTermsYesButton(it.label) || FieldMatcher.isAgreement(it.label) }
    }

    private fun setText(node: AccessibilityNodeInfo, value: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun spokenControl(label: String, sandbox: Boolean): String {
        return if (sandbox) label.replace(Regex("\\blink\\b", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+"), " ").trim()
        else label
    }

    data class FillResult(
        val filled: Int,
        val agreementLabel: String?,
        val reachedTerms: Boolean,
        val passwordSeen: Boolean
    )
}
