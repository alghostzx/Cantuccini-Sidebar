package com.cantuccini.sidebar

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

class CantucciniAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: we never inspect screen content or events.
    }

    override fun onInterrupt() {
        // No ongoing feedback to interrupt.
    }

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        super.onDestroy()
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
    }
}
