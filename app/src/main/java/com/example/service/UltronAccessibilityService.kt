package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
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

data class UiNodeSummary(
    val index: Int,
    val label: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val centerX: Int,
    val centerY: Int
)

class UltronAccessibilityService : AccessibilityService() {

    private var cachedNodes: List<AccessibilityNodeInfo> = emptyList()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Observed passively for live UI inspection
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

    fun getActivePackageName(): String {
        return rootInActiveWindow?.packageName?.toString().orEmpty().ifBlank { "unknown" }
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

    fun inspectScreenUiTree(): List<UiNodeSummary> {
        val root = rootInActiveWindow ?: return emptyList()
        val rawNodes = mutableListOf<AccessibilityNodeInfo>()
        val summaries = mutableListOf<UiNodeSummary>()
        collectInteractiveNodes(root, rawNodes, summaries, depth = 0)
        cachedNodes = rawNodes
        return summaries
    }

    fun formatUiTreeForAgent(nodes: List<UiNodeSummary>): String {
        if (nodes.isEmpty()) return "No interactive UI elements found on screen."
        return nodes.joinToString("\n") { n ->
            val tags = buildList {
                if (n.clickable) add("CLICK")
                if (n.editable) add("INPUT")
                if (n.scrollable) add("SCROLL")
            }.joinToString(",")
            "[${n.index}] (${tags.ifBlank { "TEXT" }}) \"${n.label}\" @(${n.centerX},${n.centerY})"
        }
    }

    fun tapNodeByIndex(index: Int): Boolean {
        val node = cachedNodes.getOrNull(index) ?: return false
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
            current = current.parent
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            return tapAtCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
        }
        return false
    }

    fun tapNodeByText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(target)
        for (node in matches) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable) {
                    if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                }
                current = current.parent
            }
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                return tapAtCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
            }
        }
        return false
    }

    fun typeTextIntoFocusedOrBestField(text: String, hintQuery: String? = null): Boolean {
        val root = rootInActiveWindow ?: return false
        val editables = mutableListOf<AccessibilityNodeInfo>()
        collectEditableNodes(root, editables, depth = 0)

        val chosen: AccessibilityNodeInfo? = when {
            !hintQuery.isNullOrBlank() -> editables.firstOrNull { node ->
                val txt = node.text?.toString().orEmpty()
                val desc = node.contentDescription?.toString().orEmpty()
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.toString().orEmpty()
                } else ""
                txt.contains(hintQuery, ignoreCase = true) ||
                    desc.contains(hintQuery, ignoreCase = true) ||
                    hint.contains(hintQuery, ignoreCase = true)
            } ?: editables.firstOrNull { it.isFocused } ?: editables.firstOrNull()

            else -> editables.firstOrNull { it.isFocused } ?: editables.firstOrNull()
        }

        if (chosen == null) return false
        chosen.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        chosen.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = chosen.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (setOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chosen.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return setOk
    }

    fun tapAtCoordinates(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun swipeDirection(direction: String): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat().coerceAtLeast(400f)
        val h = dm.heightPixels.toFloat().coerceAtLeast(600f)
        val (x1, y1, x2, y2) = when (direction.uppercase()) {
            "UP" -> listOf(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.25f)
            "DOWN" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.75f)
            "LEFT" -> listOf(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f)
            "RIGHT" -> listOf(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f)
            else -> return false
        }
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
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
        val root = rootInActiveWindow ?: return swipeDirection(if (forward) "UP" else "DOWN")
        val scrollable = findScrollableNode(root)
            ?: return swipeDirection(if (forward) "UP" else "DOWN")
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

    private fun collectEditableNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>,
        depth: Int
    ) {
        if (depth > 20 || out.size >= 15) return
        if (node.isEditable) out.add(node)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectEditableNodes(child, out, depth + 1)
        }
    }

    private fun collectInteractiveNodes(
        node: AccessibilityNodeInfo,
        rawOut: MutableList<AccessibilityNodeInfo>,
        summaryOut: MutableList<UiNodeSummary>,
        depth: Int
    ) {
        if (depth > 20 || summaryOut.size >= 45) return
        val txt = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.trim().orEmpty()
        } else ""
        val label = txt.ifBlank { desc }.ifBlank { hint }
        val isInteresting = node.isClickable || node.isEditable || node.isScrollable || label.isNotBlank()

        if (isInteresting && node.isVisibleToUser && (label.isNotBlank() || node.isEditable)) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val idx = rawOut.size
            rawOut.add(node)
            summaryOut.add(
                UiNodeSummary(
                    index = idx,
                    label = label.take(60).ifBlank { "Editable Field" },
                    className = node.className?.toString()?.substringAfterLast('.') ?: "View",
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    scrollable = node.isScrollable,
                    centerX = rect.centerX(),
                    centerY = rect.centerY()
                )
            )
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectInteractiveNodes(child, rawOut, summaryOut, depth + 1)
        }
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
