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
    val node: AccessibilityNodeInfo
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
        if (label.isNotBlank() || editable || node.isClickable) {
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
                node = node
            )
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, out)
        }
    }

    fun labelOf(node: AccessibilityNodeInfo): String {
        val parts = listOf(
            node.text?.toString(),
            node.contentDescription?.toString(),
            node.hintText?.toString(),
            node.viewIdResourceName?.substringAfterLast('/')
        )
        return parts.mapNotNull { it?.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")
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
