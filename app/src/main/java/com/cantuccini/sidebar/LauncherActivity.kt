package com.cantuccini.sidebar

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

/**
 * Invisible trampoline launched from the home screen or One Hand Operation+.
 * Toggles the floating overlay sidebar without interrupting the foreground app.
 */
class LauncherActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val canOverlay = Settings.canDrawOverlays(this)
        val firstRun = ConfigStore.isFirstRun(this)

        if (!canOverlay || firstRun) {
            val settingsIntent = Intent(this, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(settingsIntent)
        } else {
            SidebarOverlayManager.toggle(applicationContext)
        }

        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
