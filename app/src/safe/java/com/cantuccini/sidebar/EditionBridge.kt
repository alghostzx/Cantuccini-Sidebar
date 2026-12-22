package com.cantuccini.sidebar

import android.content.Context

object EditionBridge {
    const val EDITION_NAME = "safe"
    const val SUPPORTS_ACCESSIBILITY = false

    fun isAccessibilityRunning(): Boolean = false

    fun openQuickSettings(context: Context): Boolean = false

    fun openNotifications(context: Context): Boolean = false

    fun triggerAssistantOverlay(context: Context): Boolean = false
}
