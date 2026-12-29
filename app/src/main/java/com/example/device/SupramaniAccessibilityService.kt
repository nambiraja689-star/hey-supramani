package com.example.device

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Authorized AccessibilityService for explicit user voice commands:
 * - Navigation: Back, Home, Recents, Scroll Up/Down
 * - System: Lock screen (API 28+), Take screenshot (API 28+)
 * - Text control: Type/Edit/Clear in focused editable fields
 *
 * PRIVACY & SECURITY INVARIANT:
 * Never inspects, logs, or writes into password/PIN/OTP fields (node.isPassword == true).
 */
class SupramaniAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately do not read or store screen content passively.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    private fun isCurrentScreenSensitive(): Boolean {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString()
        if (SensitiveScreenGuard.isBlockedPackage(pkg)) return true
        return SensitiveScreenGuard.windowContainsPasswordField(root)
    }

    fun lockScreen(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }

    fun takeScreenshot(): Boolean {
        if (isCurrentScreenSensitive()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else {
            false
        }
    }

    fun scroll(down: Boolean): Boolean {
        if (isCurrentScreenSensitive()) return false
        val metrics = resources.displayMetrics
        val centerX = metrics.widthPixels * 0.5f
        val startY = if (down) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.30f
        val endY = if (down) metrics.heightPixels * 0.28f else metrics.heightPixels * 0.72f
        val path = Path().apply {
            moveTo(centerX, startY)
            lineTo(centerX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun setFocusedText(text: String, replaceExisting: Boolean): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active screen available for typing."
        if (SensitiveScreenGuard.isBlockedPackage(root.packageName?.toString())) {
            return false to "Safety block: I never act on banking, payment, wallet, password, or OTP apps."
        }
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditableNode(root)
            ?: return false to "No editable text field is focused right now. Tap a text box first."

        if (SensitiveScreenGuard.isSensitivePasswordField(target) || SensitiveScreenGuard.windowContainsPasswordField(root)) {
            return false to "Safety block: I never type into or read password, PIN, or OTP screens."
        }
        if (!target.isEditable) {
            return false to "The focused element is not editable."
        }

        val finalValue = if (replaceExisting) {
            text
        } else {
            val existing = target.text?.toString().orEmpty()
            if (existing.isBlank()) text else "$existing $text"
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, finalValue)
        }
        val success = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (success) {
            true to "Typed into the active field."
        } else {
            false to "This app blocked automated text input. Text was copied to your clipboard instead."
        }
    }

    fun clearFocusedText(): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active screen found."
        if (SensitiveScreenGuard.isBlockedPackage(root.packageName?.toString())) {
            return false to "Safety block: I never act on banking, payment, wallet, password, or OTP apps."
        }
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditableNode(root)
            ?: return false to "No editable text field is focused."

        if (SensitiveScreenGuard.isSensitivePasswordField(target) || SensitiveScreenGuard.windowContainsPasswordField(root)) {
            return false to "Safety block: I will not touch password, PIN, or OTP screens."
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
        }
        return if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            true to "Cleared the focused text field."
        } else {
            false to "Could not clear text in this app."
        }
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && !SensitiveScreenGuard.isSensitivePasswordField(node)) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        var instance: SupramaniAccessibilityService? = null
            private set
    }
}
