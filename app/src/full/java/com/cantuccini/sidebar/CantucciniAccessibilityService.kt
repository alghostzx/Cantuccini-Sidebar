package com.cantuccini.sidebar

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

class CantucciniAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: never reads or collects screen content.
    }

    override fun onInterrupt() {
        // Nothing to interrupt.
    }

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        super.onDestroy()
    }

    private fun performAssistantTrigger(): Boolean {
        // 1. Try platform GLOBAL_ACTION_ASSIST if exposed on this Android build
        try {
            val field = AccessibilityService::class.java.getField("GLOBAL_ACTION_ASSIST")
            val actionId = field.getInt(null)
            if (performGlobalAction(actionId)) return true
        } catch (_: Exception) {
        }

        // 2. Dispatch diagonal corner swipe inward to invoke the system VoiceInteractionSession overlay
        return try {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm.currentWindowMetrics.bounds
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            val path = Path().apply {
                moveTo(w - 8f, h - 8f)
                lineTo(w - (w * 0.28f), h - (h * 0.16f))
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 160L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<CantucciniAccessibilityService>? = null

        fun isRunning(): Boolean = instanceRef?.get() != null

        fun openQuickSettings(): Boolean {
            return instanceRef?.get()?.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) == true
        }

        fun openNotifications(): Boolean {
            return instanceRef?.get()?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true
        }

        fun triggerAssistantOverlay(): Boolean {
            return instanceRef?.get()?.performAssistantTrigger() == true
        }
    }
}
