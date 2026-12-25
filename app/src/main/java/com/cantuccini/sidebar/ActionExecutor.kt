package com.cantuccini.sidebar

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast

object ActionExecutor {

    private const val ACTION_SMART_SELECT = "com.sec.spen.smartselect.SMART_SELECT_PLUS_SERVICE"
    private const val SMART_CAPTURE_PKG = "com.samsung.android.app.smartcapture"
    private const val AI_SELECT_PRIMARY_CLS =
        "com.samsung.android.app.smartcapture.aiassist.controller.AiAssistSmartSelectActivity"
    private const val AI_SELECT_FALLBACK_CLS =
        "com.samsung.android.app.aiassist.controller.AiAssistSelectionHandler"
    private const val WINDOWING_MODE_FREEFORM = 5

    fun needsPreCloseDelay(type: ButtonType): Boolean {
        return type == ButtonType.ASSISTANT || type == ButtonType.AI_SELECT
    }

    fun execute(context: Context, button: SidebarButton): Boolean {
        return when (button.type) {
            ButtonType.ASSISTANT -> launchAssistant(context)
            ButtonType.AI_SELECT -> launchAiSelect(context)
            ButtonType.APP_POPUP -> launchAppPopup(context, button.packageName)
            ButtonType.APP_NORMAL -> launchAppNormal(context, button.packageName)
            ButtonType.ACTIVITY -> launchActivity(context, button.packageName, button.activityName)
            ButtonType.SHORTCUT -> launchShortcut(context, button.intentUri)
            ButtonType.MEDIA_PLAY_PAUSE -> dispatchMediaPlayPause(context)
            ButtonType.QUICK_SETTINGS -> EditionBridge.openQuickSettings(context)
            ButtonType.NOTIFICATIONS -> EditionBridge.openNotifications(context)
        }
    }

    private fun launchAssistant(context: Context): Boolean {
        // Launch transparent foreground trampoline to call official Activity.showAssist(Bundle)
        return try {
            val intent = Intent(context, AssistTrampolineActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            launchAssistantFallback(context)
        }
    }

    fun launchAssistantFallback(context: Context): Boolean {
        val pm = context.packageManager
        val candidates = listOf(
            // Samsung One UI native AI Assist gateway -> opens Gemini directly
            Intent("com.samsung.android.intent.action.AI_ASSIST")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            // Fallback: Gemini standalone entry activity if installed
            pm.getLaunchIntentForPackage("com.google.android.apps.bard")
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            // Final fallback: generic assist intent
            Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ).filterNotNull()

        for (intent in candidates) {
            if (intent.resolveActivity(pm) == null) continue
            try {
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Try next fallback
            }
        }
        toast(context, context.getString(R.string.err_assistant))
        return false
    }

    private fun launchAiSelect(context: Context): Boolean {
        val candidates = listOf(
            Intent(ACTION_SMART_SELECT).apply {
                component = ComponentName(SMART_CAPTURE_PKG, AI_SELECT_PRIMARY_CLS)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(ACTION_SMART_SELECT).apply {
                component = ComponentName(SMART_CAPTURE_PKG, AI_SELECT_FALLBACK_CLS)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        var lastError: Exception? = null
        for (intent in candidates) {
            try {
                context.startActivity(intent)
                return true
            } catch (e: Exception) {
                lastError = e
            }
        }
        val msg = if (lastError is SecurityException) {
            context.getString(R.string.err_ai_select_blocked)
        } else {
            context.getString(R.string.err_ai_select_missing)
        }
        toast(context, msg)
        return false
    }

    private fun launchAppPopup(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            toast(context, context.getString(R.string.err_app_not_found, packageName))
            return false
        }
        // Only FLAG_ACTIVITY_NEW_TASK: avoids duplicate tasks in Recents (MULTIPLE_TASK)
        // and avoids split-screen when launched from SettingsActivity (LAUNCH_ADJACENT).
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val bounds = computeDefaultPopupBounds(context)
        val options = ActivityOptions.makeBasic()
        options.launchBounds = bounds

        try {
            val method = ActivityOptions::class.java.getMethod(
                "setLaunchWindowingMode",
                Int::class.javaPrimitiveType
            )
            method.invoke(options, WINDOWING_MODE_FREEFORM)
        } catch (_: Exception) {
            // Even if hidden API is restricted, launchBounds alone triggers freeform on One UI.
        }

        return try {
            context.startActivity(launchIntent, options.toBundle())
            true
        } catch (_: Exception) {
            // Fallback to normal launch if pop-up launch fails
            launchAppNormal(context, packageName)
        }
    }

    private fun computeDefaultPopupBounds(context: Context): Rect {
        val wm = context.getSystemService(WindowManager::class.java)
        val screenBounds = wm.currentWindowMetrics.bounds
        val screenW = screenBounds.width()
        val screenH = screenBounds.height()
        val popupW = (screenW * 0.80f).toInt()
        val popupH = (screenH * 0.62f).toInt()
        val left = (screenW - popupW) / 2
        val top = (screenH - popupH) / 2
        return Rect(left, top, left + popupW, top + popupH)
    }

    private fun launchAppNormal(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            toast(context, context.getString(R.string.err_app_not_found, packageName))
            return false
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            toast(context, context.getString(R.string.err_app_open_failed))
            false
        }
    }

    fun launchActivity(context: Context, packageName: String?, activityName: String?): Boolean {
        if (packageName.isNullOrBlank() || activityName.isNullOrBlank()) return false
        val intent = Intent().apply {
            component = ComponentName(packageName, activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: SecurityException) {
            toast(context, context.getString(R.string.err_activity_protected))
            false
        } catch (_: Exception) {
            toast(context, context.getString(R.string.err_activity_open_failed))
            false
        }
    }

    fun launchShortcut(context: Context, intentUri: String?): Boolean {
        if (intentUri.isNullOrBlank()) return false
        val intent = try {
            Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME)
        } catch (_: Exception) {
            Intent(Intent.ACTION_VIEW, Uri.parse(intentUri))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            toast(context, context.getString(R.string.err_shortcut_open_failed))
            false
        }
    }

    private fun dispatchMediaPlayPause(context: Context): Boolean {
        return try {
            val audioManager = context.getSystemService(AudioManager::class.java)
            val now = SystemClock.uptimeMillis()
            val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0)
            val up = KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0)
            audioManager.dispatchMediaKeyEvent(down)
            audioManager.dispatchMediaKeyEvent(up)
            true
        } catch (_: Exception) {
            toast(context, context.getString(R.string.err_media_play_pause))
            false
        }
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}
