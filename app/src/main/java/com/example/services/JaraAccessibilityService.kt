package com.example.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Full-featured user-authorized Accessibility Service:
 * - Deep multi-window screen reading (text, contentDescription, hintText, stateDescription, paneTitle)
 * - Tap by text, long-press (press & hold) by text or coordinate
 * - Scroll / swipe gestures & text input
 * - Native screenshot capture (API 30+ takeScreenshot + API 28+ GLOBAL_ACTION_TAKE_SCREENSHOT)
 * - Back, Home, Recents, Notifications, Quick Settings
 */
class JaraAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let {
            if (it.isNotBlank()) _activePackage.value = it
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
    }

    /**
     * Reads visible text across ALL interactive windows (active app + dialogs/sheets/status overlays)
     * with deduplication so the AI understands the full screen clearly.
     */
    fun readScreenText(maxChars: Int = 3500): String {
        val seen = LinkedHashSet<String>()
        val roots = mutableListOf<AccessibilityNodeInfo>()

        try {
            rootInActiveWindow?.let { roots.add(it) }
        } catch (_: Exception) {
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                windows?.forEach { win ->
                    val r = win.root
                    if (r != null && roots.none { it == r }) {
                        roots.add(r)
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (roots.isEmpty()) return ""
        val sb = StringBuilder()
        if (_activePackage.value.isNotBlank()) {
            sb.append("[অ্যাপ: ").append(_activePackage.value).append("] ")
        }
        for (root in roots) {
            collectNodeText(root, seen, sb, maxChars, depth = 0)
            if (sb.length >= maxChars) break
        }
        return sb.toString().trim().trimEnd('|').trim()
    }

    private fun collectNodeText(
        node: AccessibilityNodeInfo?,
        seen: MutableSet<String>,
        out: StringBuilder,
        maxChars: Int,
        depth: Int
    ) {
        if (node == null || out.length >= maxChars || depth > 28) return

        val candidates = buildList {
            node.text?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            node.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                node.paneTitle?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                node.stateDescription?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }

        for (item in candidates) {
            if (seen.add(item)) {
                out.append(item).append(" | ")
                if (out.length >= maxChars) return
            }
        }

        for (i in 0 until node.childCount) {
            val child = try {
                node.getChild(i)
            } catch (_: Exception) {
                null
            }
            collectNodeText(child, seen, out, maxChars, depth + 1)
        }
    }

    fun tapByText(targetText: String): Boolean {
        val query = targetText.trim()
        if (query.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(query)
        for (node in matches) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable) {
                    return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                current = current.parent
            }
            // Coordinate fallback if view itself isn't marked clickable
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                return tapAt(rect.exactCenterX(), rect.exactCenterY())
            }
        }
        return false
    }

    fun longPressByText(targetText: String, durationMs: Long = 750L): Boolean {
        val query = targetText.trim()
        if (query.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(query)
        for (node in matches) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isLongClickable) {
                    return current.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
                }
                current = current.parent
            }
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                return longPressAt(rect.exactCenterX(), rect.exactCenterY(), durationMs)
            }
        }
        return false
    }

    fun tapAt(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun longPressAt(x: Float, y: Float, durationMs: Long = 800L): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(500L, 3000L)))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun scrollScreen(direction: String): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val h = dm.heightPixels.toFloat()
        return when (direction.uppercase()) {
            "UP", "উপরে" -> performSwipe(cx, h * 0.30f, cx, h * 0.78f, 340L)
            "LEFT", "বামে" -> performSwipe(dm.widthPixels * 0.80f, h * 0.50f, dm.widthPixels * 0.20f, h * 0.50f, 300L)
            "RIGHT", "ডানে" -> performSwipe(dm.widthPixels * 0.20f, h * 0.50f, dm.widthPixels * 0.80f, h * 0.50f, 300L)
            else -> performSwipe(cx, h * 0.78f, cx, h * 0.28f, 340L)
        }
    }

    fun typeIntoFocusedField(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun performSwipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 350L): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun takeScreenshotNow(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else {
            false
        }
    }

    fun takeScreenshotBitmap(onResult: (android.graphics.Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val hw = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            val bmp = try {
                                android.graphics.Bitmap.wrapHardwareBuffer(hw, colorSpace)
                                    ?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                            } catch (_: Exception) {
                                null
                            } finally {
                                hw.close()
                            }
                            onResult(bmp)
                        }

                        override fun onFailure(errorCode: Int) {
                            onResult(null)
                        }
                    }
                )
            } catch (_: Exception) {
                onResult(null)
            }
        } else {
            onResult(null)
        }
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    companion object {
        @Volatile
        var instance: JaraAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()
    }
}
