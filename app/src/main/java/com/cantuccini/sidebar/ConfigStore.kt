package com.cantuccini.sidebar

import android.content.Context

object ConfigStore {
    private const val PREFS_NAME = "cantuccini_sidebar_prefs"
    private const val KEY_CONFIG_JSON = "config_json"
    private const val KEY_INITIALIZED = "initialized"

    fun load(context: Context): SidebarConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CONFIG_JSON, null) ?: return defaultInitialConfig(context)
        return try {
            ConfigSerializer.fromJson(raw)
        } catch (_: Exception) {
            defaultInitialConfig(context)
        }
    }

    fun save(context: Context, config: SidebarConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_CONFIG_JSON, ConfigSerializer.toJson(config))
            .putBoolean(KEY_INITIALIZED, true)
            .commit()
    }

    fun isFirstRun(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getBoolean(KEY_INITIALIZED, false)
    }

    fun markInitialized(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
    }

    fun defaultInitialConfig(context: Context): SidebarConfig {
        val base = mutableListOf(
            SidebarButton(type = ButtonType.ASSISTANT, label = context.getString(R.string.type_assistant)),
            SidebarButton(type = ButtonType.AI_SELECT, label = "AI Select")
        )
        if (EditionBridge.SUPPORTS_ACCESSIBILITY) {
            base.add(SidebarButton(type = ButtonType.QUICK_SETTINGS, label = context.getString(R.string.type_quick_settings)))
            base.add(SidebarButton(type = ButtonType.NOTIFICATIONS, label = context.getString(R.string.type_notifications)))
        }
        return SidebarConfig(
            buttons = base,
            appearance = AppearanceConfig()
        )
    }
}
