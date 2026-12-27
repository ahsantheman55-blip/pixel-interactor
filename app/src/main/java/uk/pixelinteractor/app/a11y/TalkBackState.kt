package uk.pixelinteractor.app.a11y

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager

object TalkBackState {
    private const val TALKBACK = "com.google.android.marvin.talkback"

    /**
     * Best-effort check. Android does not always make TalkBack's stopped state obvious,
     * and a normal app cannot switch TalkBack off.
     */
    fun isTalkBackOn(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        if (!manager.isEnabled) return false
        val enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabled.any { info ->
            val id = info.id.lowercase()
            val pkg = info.resolveInfo?.serviceInfo?.packageName.orEmpty()
            pkg == TALKBACK || id.contains("talkback")
        }
    }

    fun sandboxLikely(context: Context): Boolean = !isTalkBackOn(context)
}
