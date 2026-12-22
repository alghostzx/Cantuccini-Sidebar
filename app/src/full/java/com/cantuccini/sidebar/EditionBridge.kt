package com.cantuccini.sidebar

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

object EditionBridge {
    const val EDITION_NAME = "full"
    const val SUPPORTS_ACCESSIBILITY = true

    fun isAccessibilityRunning(): Boolean = CantucciniAccessibilityService.isRunning()

    fun openQuickSettings(context: Context): Boolean {
        if (CantucciniAccessibilityService.openQuickSettings()) return true
        promptAccessibility(context)
        return false
    }

    fun openNotifications(context: Context): Boolean {
        if (CantucciniAccessibilityService.openNotifications()) return true
        promptAccessibility(context)
        return false
    }

    fun triggerAssistantOverlay(context: Context): Boolean {
        if (!CantucciniAccessibilityService.isRunning()) return false
        return CantucciniAccessibilityService.triggerAssistantOverlay()
    }

    private fun promptAccessibility(context: Context) {
        Toast.makeText(
            context.applicationContext,
            "Ative 'Cantuccini Sidebar (Full)' em Acessibilidade.",
            Toast.LENGTH_SHORT
        ).show()
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
