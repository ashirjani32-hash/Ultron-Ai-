package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

enum class ScreenControlAction {
    BACK,
    HOME,
    RECENTS,
    NOTIFICATIONS,
    QUICK_SETTINGS,
    SCROLL_DOWN,
    SCROLL_UP,
    LOCK_SCREEN
}

class UltronAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Event stream observed passively for real-time screen queries
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun readVisibleScreenText(): String {
        val root = rootInActiveWindow ?: return "No active window detected."
        val collected = mutableListOf<String>()
        collectTextNodes(root, collected, depth = 0)
        return if (collected.isEmpty()) {
            "Screen active (${root.packageName ?: "unknown"}), no readable text nodes found."
        } else {
            collected.distinct().take(40).joinToString(" • ")
        }
    }

    fun tapNodeByText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(target)
        for (node in matches) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable) {
                    return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                current = current.parent
            }
        }
        return false
    }

    fun executeAction(action: ScreenControlAction): Boolean {
        return when (action) {
            ScreenControlAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            ScreenControlAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            ScreenControlAction.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            ScreenControlAction.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            ScreenControlAction.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            ScreenControlAction.LOCK_SCREEN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                } else false
            }
            ScreenControlAction.SCROLL_DOWN -> scrollWindow(forward = true)
            ScreenControlAction.SCROLL_UP -> scrollWindow(forward = false)
        }
    }

    private fun scrollWindow(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollable = findScrollableNode(root) ?: return false
        val act = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return scrollable.performAction(act)
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollableNode(child)
            if (found != null) return found
        }
        return null
    }

    private fun collectTextNodes(node: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
        if (depth > 18 || out.size >= 50) return
        val txt = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        if (!txt.isNullOrBlank()) out.add(txt)
        else if (!desc.isNullOrBlank()) out.add(desc)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectTextNodes(child, out, depth + 1)
        }
    }

    companion object {
        @Volatile
        var instance: UltronAccessibilityService? = null
            private set

        fun isAccessibilityEnabled(context: Context): Boolean {
            if (instance != null) return true
            val expected = ComponentName(context, UltronAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }
}
