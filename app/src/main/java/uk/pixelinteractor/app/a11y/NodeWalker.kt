package uk.pixelinteractor.app.a11y

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import uk.pixelinteractor.app.profile.FieldMatcher

data class ScreenNode(
    val label: String,
    val className: String,
    val viewId: String,
    val clickable: Boolean,
    val editable: Boolean,
    val password: Boolean,
    val heading: Boolean,
    val checkable: Boolean,
    val bounds: Rect,
    val node: AccessibilityNodeInfo,
    val enabled: Boolean = true,
    val visible: Boolean = true
)

object NodeWalker {
    fun walk(root: AccessibilityNodeInfo?): List<ScreenNode> {
        if (root == null) return emptyList()
        val out = mutableListOf<ScreenNode>()
        collect(root, out)
        return out
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<ScreenNode>) {
        val label = labelOf(node)
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val editable = node.isEditable || node.className?.contains("EditText") == true
        val visible = try {
            node.isVisibleToUser
        } catch (_: Exception) {
            true
        }
        if (visible && (label.isNotBlank() || editable || node.isClickable || node.isCheckable)) {
            out += ScreenNode(
                label = label,
                className = node.className?.toString().orEmpty(),
                viewId = node.viewIdResourceName.orEmpty(),
                clickable = node.isClickable,
                editable = editable,
                password = node.isPassword || FieldMatcher.isSecret(label, node.isPassword),
                heading = node.isHeading,
                checkable = node.isCheckable,
                bounds = bounds,
                node = node,
                enabled = node.isEnabled,
                visible = visible
            )
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, out)
        }
    }

    fun labelOf(node: AccessibilityNodeInfo): String {
        val labelled = try {
            node.labeledBy?.let { labelOfSelf(it) }
        } catch (_: Exception) {
            null
        }
        val nearby = node.parent?.let { parent ->
            (0 until parent.childCount).mapNotNull { parent.getChild(it) }
                .map { labelOfSelf(it) }
                .firstOrNull { it.isNotBlank() && it != labelOfSelf(node) }
        }
        val parts = listOf(
            node.text?.toString(),
            node.contentDescription?.toString(),
            node.hintText?.toString(),
            labelled,
            nearby,
            node.viewIdResourceName?.substringAfterLast('/')?.replace('_', ' ')
        )
        return parts.mapNotNull { it?.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")
    }

    fun destinationOf(node: AccessibilityNodeInfo): String {
        val extras = node.extras
        val keys = listOf("targetUrl", "url", "android.view.accessibility.extra.DATA_TEXT", "chromeRole")
        keys.forEach { key ->
            val value = extras?.getCharSequence(key)?.toString().orEmpty()
            if (value.startsWith("http")) return value
        }
        val text = listOf(node.text?.toString(), node.contentDescription?.toString()).joinToString(" ")
        return Regex("""https?://\S+""").find(text)?.value.orEmpty()
    }

    private fun labelOfSelf(node: AccessibilityNodeInfo): String {
        return listOf(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
            .mapNotNull { it?.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")
    }

    fun clickableSelfOrParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var hops = 0
        while (current != null && hops < 6) {
            if (current.isClickable) return current
            current = current.parent
            hops++
        }
        return if (node.isClickable) node else null
    }

    fun bestMatch(nodes: List<ScreenNode>, query: String, predicate: (ScreenNode) -> Boolean = { true }): ScreenNode? {
        val q = query.lowercase().trim()
        if (q.isEmpty()) return null
        val filtered = nodes.filter(predicate)
        filtered.firstOrNull { it.label.lowercase() == q }?.let { return it }
        filtered.firstOrNull { it.label.lowercase().contains(q) }?.let { return it }
        val words = q.split(" ").filter { it.length > 2 }
        return filtered.maxByOrNull { node ->
            words.count { node.label.lowercase().contains(it) }
        }?.takeIf { node -> words.any { node.label.lowercase().contains(it) } }
    }
}
