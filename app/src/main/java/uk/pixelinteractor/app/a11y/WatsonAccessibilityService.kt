package uk.pixelinteractor.app.a11y

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import uk.pixelinteractor.app.profile.FieldMatcher
import uk.pixelinteractor.app.profile.KnownDetails
import java.util.concurrent.Executors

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
    var onAppChanged: ((String) -> Unit)? = null
    var onLearnedControl: ((String, String) -> Unit)? = null
    private var lastPromptedLabel: String = ""
    private val editHistory = mutableListOf<EditVisit>()
    var stayHere: Boolean = false
    var documentPercent: Int = 0
        private set
    var linkIndex: Int = 0
    var acrobatIndex: Int = 0
    private val screenshotExecutor = Executors.newSingleThreadExecutor()

    data class EditVisit(val label: String, val bounds: Rect)

    override fun onServiceConnected() {
        instance = this
        val mic = androidx.core.content.ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (mic) {
            try {
                val listen = Intent(this, uk.pixelinteractor.app.listen.ListenService::class.java)
                if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(listen) else startService(listen)
            } catch (_: Exception) {
            }
        }
        uk.pixelinteractor.app.WatsonSession.ensure(this)
        onAppChanged = { pkg ->
            uk.pixelinteractor.app.WatsonSession.store.update { it.copy(lastApp = pkg) }
            if (pkg.isNotBlank()) {
                uk.pixelinteractor.app.WatsonSession.store.recordEvent("navigation", pkg)
                uk.pixelinteractor.app.WatsonSession.phaseTwo.trackOpenApp(pkg)
            }
        }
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
        event.packageName?.toString()?.let { pkg ->
            if (pkg.isBlank() || uk.pixelinteractor.app.talk.RelayPlan.isKeyboard(pkg)) return@let
            if (pkg != foregroundPackage) {
                foregroundPackage = pkg
                onAppChanged?.invoke(pkg)
            } else {
                foregroundPackage = pkg
            }
        }
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED || event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            event.source?.let { source ->
                lastFocusedEditable = if (source.isEditable) source else lastFocusedEditable
                onLearnedControl?.invoke(NodeWalker.labelOf(source), source.viewIdResourceName.orEmpty())
            }
        }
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

    fun activeWindowPackage(): String = root()?.packageName?.toString().orEmpty()

    fun bringWatson(): Boolean {
        return try {
            val intent = Intent(this, uk.pixelinteractor.app.MainActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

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

    fun captureAndRead(done: (List<uk.pixelinteractor.app.trouble.OcrReader.Line>) -> Unit = {}) {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            done(emptyList())
            return
        }
        takeScreenshot(
            android.view.Display.DEFAULT_DISPLAY,
            screenshotExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val bitmap = android.graphics.Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                    screenshot.hardwareBuffer.close()
                    if (bitmap == null) {
                        done(emptyList())
                        return
                    }
                    uk.pixelinteractor.app.trouble.OcrReader.readLines(bitmap, done)
                }
                override fun onFailure(errorCode: Int) { done(emptyList()) }
            }
        )
    }

    fun tapNamed(name: String, omitLinkWord: Boolean): String {
        val match = NodeWalker.bestMatch(nodes(), name) { it.clickable || it.editable || it.label.isNotBlank() }
            ?: return "I cannot find $name on this screen. The other app has to expose that control."
        return tapNode(match)
    }

    fun tapNode(match: ScreenNode): String {
        val target = NodeWalker.clickableSelfOrParent(match.node) ?: match.node
        val clicked = target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (clicked) return "Tapped ${match.label.ifBlank { "that control" }}."
        val bounds = match.bounds
        val gestured = tapAt(bounds.centerX().toFloat(), bounds.centerY().toFloat())
        return if (gestured) "Tapped ${match.label.ifBlank { "that control" }}."
        else "I could not tap ${match.label.ifBlank { "that control" }}."
    }

    fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun enterText(node: AccessibilityNodeInfo, value: String, append: Boolean = false): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val current = node.text?.toString().orEmpty()
        val next = if (append) current + value else value
        if (setText(node, next)) return true
        return try {
            val clip = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clip.setPrimaryClip(android.content.ClipData.newPlainText("Watson", next))
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (_: Exception) {
            false
        }
    }

    fun swipeDir(direction: String): Boolean {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels * 0.5f
        val cy = metrics.heightPixels * 0.55f
        val dx = metrics.widthPixels * 0.35f
        val dy = metrics.heightPixels * 0.28f
        return when (direction) {
            "left" -> swipe(cx + dx, cy, cx - dx, cy, 280)
            "right" -> swipe(cx - dx, cy, cx + dx, cy, 280)
            "up" -> swipe(cx, cy + dy, cx, cy - dy, 280)
            else -> swipe(cx, cy - dy, cx, cy + dy, 280)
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

    /**
     * Acrobat jumps move accessibility focus. They do not take over touch,
     * so TalkBack can keep reading. Watson never switches TalkBack off.
     */
    fun acrobatJump(kind: String, sandbox: Boolean): String {
        val all = nodes()
        if (all.isEmpty()) return "I cannot read this screen for an acrobat jump."
        val headings = all.filter { it.heading && it.label.isNotBlank() }
        val useful = all.filter { it.label.length > 2 && (it.clickable || it.heading || it.editable) }
        val pool = if (headings.size >= 2) headings else useful.ifEmpty { all }
        val target = when {
            kind.contains("back") -> {
                acrobatIndex = (acrobatIndex - 1).coerceAtLeast(0)
                pool[acrobatIndex]
            }
            kind.contains("somersault") -> {
                acrobatIndex = pool.lastIndex
                pool.last()
            }
            kind.contains("high") -> {
                acrobatIndex = (acrobatIndex + 3).coerceAtMost(pool.lastIndex)
                pool[acrobatIndex]
            }
            else -> {
                acrobatIndex = (acrobatIndex + 2).coerceAtMost(pool.lastIndex)
                pool[acrobatIndex]
            }
        }
        target.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        target.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return "Acrobat jump to ${spokenControl(target.label.ifBlank { "the next control" }, sandbox)}."
    }

    fun clickFocusedOrNamed(name: String, sandbox: Boolean): String {
        return tapNamed(name, sandbox)
    }

    fun guessUrl(): String {
        val labels = nodes().map { it.label }
        val hit = labels.firstOrNull { it.contains("http://") || it.contains("https://") || it.contains("www.") }
        if (hit != null) {
            val match = Regex("""https?://\S+|www\.\S+""").find(hit)?.value
            if (match != null) return if (match.startsWith("www.")) "https://$match" else match
        }
        return ""
    }

    fun screenReplica(): String {
        val all = nodes()
        if (all.isEmpty()) return "I cannot copy this screen. The other app may hide its controls."
        val height = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val lines = all.take(18).map { node ->
            val band = when {
                node.bounds.centerY() < height / 3 -> "top"
                node.bounds.centerY() < height * 2 / 3 -> "middle"
                else -> "bottom"
            }
            val role = when {
                node.password -> "password box"
                node.editable -> "text box"
                node.clickable -> "control"
                node.heading -> "heading"
                else -> "text"
            }
            "$band $role: ${node.label.ifBlank { "unlabelled" }}"
        }
        return "Screen replica. ${lines.joinToString(". ")}."
    }

    fun difficultControls(): String {
        val all = nodes()
        val unlabeled = all.filter { it.clickable && it.label.isBlank() }
        val tiny = all.filter { it.clickable && it.bounds.width() in 1..48 }
        val bits = mutableListOf<String>()
        if (unlabeled.isNotEmpty()) bits += "${unlabeled.size} unlabelled controls."
        if (tiny.isNotEmpty()) bits += "${tiny.size} very small controls."
        val named = all.filter { it.clickable && it.label.isNotBlank() }.map { it.label }.distinct().take(8)
        if (named.isNotEmpty()) bits += "Named controls: ${named.joinToString("; ")}."
        if (bits.isEmpty()) bits += "I can see labelled controls. The trouble may be the layout, not missing names."
        return bits.joinToString(" ")
    }

    fun takeScreenBitmap(done: (Bitmap?, String) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) {
            done(null, "Screenshots from Watson need Android 11 or later.")
            return
        }
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                screenshotExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bitmap = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                            ?.copy(Bitmap.Config.ARGB_8888, false)
                        screenshot.hardwareBuffer.close()
                        done(bitmap, if (bitmap == null) "The screenshot could not be read." else "")
                    }

                    override fun onFailure(errorCode: Int) {
                        done(null, "Android refused the screenshot. Secure screens often block this.")
                    }
                }
            )
        } catch (_: Exception) {
            done(null, "The screenshot failed.")
        }
    }

    fun newsStart(): String {
        val all = nodes()
        val heading = all.firstOrNull { it.heading && it.label.length > 8 }
            ?: all.firstOrNull { it.label.length > 40 && !it.clickable }
        if (heading == null) return jumpToContent()
        heading.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        return "Headline. ${heading.label}"
    }

    fun visibleText(): String {
        return nodes().map { it.label }.filter { it.length > 2 }.distinct().joinToString("\n")
    }

    fun focusPromptBox(): String {
        val hints = listOf("message", "prompt", "ask", "search", "textbox", "chat", "type")
        val editable = nodes().filter { it.editable && !it.password }
        val match = editable.firstOrNull { node ->
            hints.any { node.label.contains(it, true) || node.className.contains("Edit", true) }
        } ?: editable.firstOrNull()
        if (match == null) return "I cannot see a prompt box on this screen yet."
        match.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        match.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        lastFocusedEditable = match.node
        return "Focus is on the input box."
    }

    fun captureAiReply(): String {
        val chrome = listOf(
            "chrome", "address bar", "search or type", "tab", "tabs", "menu", "more options",
            "home", "back", "forward", "refresh", "bookmark", "download", "share",
            "google search", "url", "navigate", "toolbar", "new chat", "send message"
        )
        val labels = nodes().map { it.label.trim() }.filter { label ->
            label.length > 24 && chrome.none { label.lowercase() == it || (label.lowercase().contains(it) && label.length < 60) }
        }.distinct()
        return labels.joinToString("\n\n")
    }

    fun articleTextFromScreen(): String {
        val chrome = listOf(
            "chrome", "address bar", "search or type", "tab", "tabs", "menu", "more options",
            "home", "back", "forward", "refresh", "bookmark", "download", "share",
            "google search", "url", "http", "www.", "navigate", "toolbar"
        )
        val labels = nodes().map { it.label.trim() }.filter { label ->
            label.length > 28 && chrome.none { label.lowercase().contains(it) && label.length < 80 }
        }.distinct()
        return labels.joinToString("\n\n")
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

    fun currentPlace(): String {
        val heading = nodes().firstOrNull { it.heading && it.label.isNotBlank() }?.label
        val title = heading ?: nodes().map { it.label }.firstOrNull { it.length > 8 }.orEmpty()
        val app = foregroundPackage.ifBlank { "this app" }
        return if (title.isBlank()) app else "$app, $title"
    }

    fun openAppPackages(): List<String> {
        return try {
            windows.mapNotNull { it.root?.packageName?.toString() }.distinct()
        } catch (_: Exception) {
            listOfNotNull(foregroundPackage.takeIf { it.isNotBlank() })
        }
    }

    fun landNearPlay(): String {
        val labels = listOf("play", "play video", "watch", "play trailer")
        val match = nodes().firstOrNull { node ->
            labels.any { node.label.equals(it, true) || node.label.contains(it, true) } && (node.clickable || node.label.isNotBlank())
        }
        if (match != null) {
            match.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
            match.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            return "Landed near ${match.label.ifBlank { "the play control" }}. TalkBack can take it from here."
        }
        val heading = nodes().firstOrNull { it.heading && it.label.isNotBlank() }
        if (heading != null) {
            heading.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
            return "I could not see a play control. Focus is on ${heading.label}. TalkBack can take it from here."
        }
        return "I opened the screen. I could not see a play control. TalkBack can take it from here."
    }

    fun importantComments(): String {
        val comments = nodes().map { it.label }.filter {
            it.contains("comment", true) || it.length in 40..180
        }.distinct().take(3)
        if (comments.isEmpty()) return "I could not read important comments from this screen."
        return "Comments first: ${comments.joinToString(" ")}"
    }

    fun focusStart(label: String): String {
        val match = if (label.isBlank()) {
            nodes().firstOrNull { it.heading && it.label.isNotBlank() } ?: nodes().firstOrNull { it.label.isNotBlank() }
        } else {
            NodeWalker.bestMatch(nodes(), label) { it.label.isNotBlank() }
                ?: nodes().firstOrNull { it.label.contains(label, true) }
        } ?: return "I cannot find the saved start point on this screen."
        match.node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        match.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return "Moved focus to ${match.label.ifBlank { "the saved start point" }}. TalkBack can take it from here."
    }

    fun selectAdvice(topic: String): String {
        val fields = nodes().filter { it.editable && !it.password }
        val hits = nodes().filter { topic.isBlank() || it.label.contains(topic, true) }.map { it.label }.filter { it.isNotBlank() }.distinct().take(6)
        val fieldBit = if (fields.isEmpty()) "I can see no text box." else "Text boxes: ${fields.joinToString("; ") { it.label.ifBlank { "unlabelled" } }}."
        val hitBit = if (hits.isEmpty()) "I cannot see that text on this screen." else "I can see: ${hits.joinToString("; ")}."
        return "$fieldBit $hitBit To select, move TalkBack to the text, then use TalkBack's selection. I will not switch TalkBack off."
    }

    fun tapAdvice(): String {
        val height = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val controls = nodes().filter { it.clickable && it.label.isNotBlank() }.take(8).map { node ->
            val band = when {
                node.bounds.centerY() < height / 3 -> "top"
                node.bounds.centerY() < height * 2 / 3 -> "middle"
                else -> "bottom"
            }
            "${node.label} at the $band"
        }
        if (controls.isEmpty()) return "I cannot see labelled places to tap."
        return "Places you could tap: ${controls.joinToString("; ")}."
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

    private var listOverlay: android.view.View? = null

    fun showList(lines: List<String>) {
        closeList()
        if (lines.isEmpty()) return
        try {
            val list = android.widget.ListView(this)
            list.adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_list_item_1, lines)
            list.setBackgroundColor(0xEEFFFFFF.toInt())
            list.contentDescription = "Watson list. Nothing is activated until chosen."
            val params = android.view.WindowManager.LayoutParams(
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                android.graphics.PixelFormat.TRANSLUCENT
            )
            params.gravity = android.view.Gravity.BOTTOM
            val wm = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
            wm.addView(list, params)
            listOverlay = list
        } catch (_: Exception) {
        }
    }

    fun closeList() {
        val view = listOverlay ?: return
        try {
            val wm = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
            wm.removeView(view)
        } catch (_: Exception) {
        }
        listOverlay = null
    }
}
