package com.cantuccini.sidebar

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.provider.Settings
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
            ButtonType.QUICK_SETTINGS -> launchQuickSettings(context)
            ButtonType.NOTIFICATIONS -> launchNotifications(context)
        }
    }

    private fun launchAssistant(context: Context): Boolean {
        val candidates = listOf(
            Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in candidates) {
            try {
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Try next fallback
            }
        }
        toast(context, "Não foi possível abrir o Assistente padrão.")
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
            "AI Select bloqueado por permissão do sistema (SecurityException)."
        } else {
            "AI Select não encontrado neste aparelho."
        }
        toast(context, msg)
        return false
    }

    private fun launchAppPopup(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            toast(context, "App não encontrado: $packageName")
            return false
        }
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        )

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
            toast(context, "App não encontrado: $packageName")
            return false
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            toast(context, "Falha ao abrir app.")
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
            toast(context, "Activity protegida/não exportada.")
            false
        } catch (_: Exception) {
            toast(context, "Não foi possível abrir esta Activity.")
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
            toast(context, "Não foi possível abrir o atalho.")
            false
        }
    }

    private fun launchQuickSettings(context: Context): Boolean {
        if (CantucciniAccessibilityService.openQuickSettings()) return true
        promptAccessibility(context)
        return false
    }

    private fun launchNotifications(context: Context): Boolean {
        if (CantucciniAccessibilityService.openNotifications()) return true
        promptAccessibility(context)
        return false
    }

    private fun promptAccessibility(context: Context) {
        toast(context, "Ative 'Cantuccini Sidebar (Painéis)' em Acessibilidade.")
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}
