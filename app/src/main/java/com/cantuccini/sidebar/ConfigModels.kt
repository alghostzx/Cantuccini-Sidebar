package com.cantuccini.sidebar

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ButtonType(
    val wireName: String,
    val isUnique: Boolean,
    val requiresAccessibility: Boolean = false
) {
    ASSISTANT("assistant", true),
    AI_SELECT("ai_select", true),
    APP_POPUP("app_popup", false),
    APP_NORMAL("app_normal", false),
    ACTIVITY("activity", false),
    SHORTCUT("shortcut", false),
    MEDIA_PLAY_PAUSE("media_play_pause", true),
    QUICK_SETTINGS("quick_settings", true, requiresAccessibility = true),
    NOTIFICATIONS("notifications", true, requiresAccessibility = true);

    companion object {
        fun fromWireName(name: String?): ButtonType? =
            entries.firstOrNull { it.wireName == name }
    }
}

enum class SidebarSide(val wireName: String) {
    LEFT("left"),
    RIGHT("right");

    companion object {
        fun fromWireName(name: String?): SidebarSide =
            entries.firstOrNull { it.wireName == name } ?: RIGHT
    }
}

data class SidebarButton(
    val id: String = UUID.randomUUID().toString(),
    val type: ButtonType,
    val label: String,
    val packageName: String? = null,
    val activityName: String? = null,
    val intentUri: String? = null,
    val iconBase64: String? = null
)

data class AppearanceConfig(
    val side: SidebarSide = SidebarSide.RIGHT,
    val verticalPositionPercent: Int = 50,
    val maxHeightPercent: Int = 65,
    val iconSizeDp: Int = 36,
    val animationDurationMs: Int = 180,
    val backgroundColorHex: String = "#2B2D31",
    val backgroundOpacityPercent: Int = 58,
    val blurRadiusPx: Int = 42,
    val noiseOpacityPercent: Int = 6,
    val showSettingsGear: Boolean = true
)

data class SidebarConfig(
    val buttons: List<SidebarButton> = emptyList(),
    val appearance: AppearanceConfig = AppearanceConfig()
)

object ConfigRules {
    const val DEFAULT_BG_HEX = "#2B2D31"
    const val DEFAULT_BG_RGB = 0x2B2D31

    fun canAddButton(existing: List<SidebarButton>, type: ButtonType): Boolean {
        if (!type.isUnique) return true
        return existing.none { it.type == type }
    }

    fun moveButton(list: List<SidebarButton>, index: Int, delta: Int): List<SidebarButton> {
        val target = index + delta
        if (index !in list.indices || target !in list.indices) return list
        val mutable = list.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        return mutable
    }

    fun clampAppearance(a: AppearanceConfig): AppearanceConfig {
        val cleanHex = normalizeHexColor(a.backgroundColorHex)
        return a.copy(
            verticalPositionPercent = a.verticalPositionPercent.coerceIn(0, 100),
            maxHeightPercent = a.maxHeightPercent.coerceIn(25, 95),
            iconSizeDp = a.iconSizeDp.coerceIn(24, 56),
            animationDurationMs = a.animationDurationMs.coerceIn(0, 800),
            backgroundColorHex = cleanHex,
            backgroundOpacityPercent = a.backgroundOpacityPercent.coerceIn(10, 100),
            blurRadiusPx = a.blurRadiusPx.coerceIn(0, 120),
            noiseOpacityPercent = a.noiseOpacityPercent.coerceIn(0, 25)
        )
    }

    fun normalizeHexColor(raw: String?): String {
        val trimmed = raw?.trim()?.removePrefix("#") ?: return DEFAULT_BG_HEX
        val hex6 = when (trimmed.length) {
            6 -> trimmed
            8 -> trimmed.substring(2) // strip alpha if user pasted AARRGGBB
            else -> return DEFAULT_BG_HEX
        }
        return if (hex6.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            "#${hex6.uppercase()}"
        } else {
            DEFAULT_BG_HEX
        }
    }

    fun parseRgbColor(hex: String?, fallbackRgb: Int = DEFAULT_BG_RGB): Int {
        val normalized = normalizeHexColor(hex)
        return normalized.removePrefix("#").toIntOrNull(16) ?: fallbackRgb
    }

    fun argbWithOpacityPercent(hex: String?, opacityPercent: Int): Int {
        val rgb = parseRgbColor(hex)
        val alpha = ((opacityPercent.coerceIn(0, 100) * 255) / 100) and 0xFF
        return (alpha shl 24) or (rgb and 0xFFFFFF)
    }

    fun isLightColor(rgb: Int): Boolean {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return luminance > 0.62
    }
}

object ConfigSerializer {
    private const val SCHEMA_VERSION = 1

    fun toJson(config: SidebarConfig): String {
        val root = JSONObject()
        root.put("version", SCHEMA_VERSION)

        val clamped = ConfigRules.clampAppearance(config.appearance)
        val appObj = JSONObject().apply {
            put("side", clamped.side.wireName)
            put("verticalPositionPercent", clamped.verticalPositionPercent)
            put("maxHeightPercent", clamped.maxHeightPercent)
            put("iconSizeDp", clamped.iconSizeDp)
            put("animationDurationMs", clamped.animationDurationMs)
            put("backgroundColorHex", clamped.backgroundColorHex)
            put("backgroundOpacityPercent", clamped.backgroundOpacityPercent)
            put("blurRadiusPx", clamped.blurRadiusPx)
            put("noiseOpacityPercent", clamped.noiseOpacityPercent)
            put("showSettingsGear", clamped.showSettingsGear)
        }
        root.put("appearance", appObj)

        val buttonsArr = JSONArray()
        for (btn in config.buttons) {
            val obj = JSONObject().apply {
                put("id", btn.id)
                put("type", btn.type.wireName)
                put("label", btn.label)
                if (btn.packageName != null) put("packageName", btn.packageName)
                if (btn.activityName != null) put("activityName", btn.activityName)
                if (btn.intentUri != null) put("intentUri", btn.intentUri)
                if (btn.iconBase64 != null) put("iconBase64", btn.iconBase64)
            }
            buttonsArr.put(obj)
        }
        root.put("buttons", buttonsArr)
        return root.toString(2)
    }

    fun fromJson(json: String): SidebarConfig {
        val root = JSONObject(json)
        val appObj = root.optJSONObject("appearance") ?: JSONObject()
        val appearance = ConfigRules.clampAppearance(
            AppearanceConfig(
                side = SidebarSide.fromWireName(appObj.optString("side", "right")),
                verticalPositionPercent = appObj.optInt("verticalPositionPercent", 50),
                maxHeightPercent = appObj.optInt("maxHeightPercent", 65),
                iconSizeDp = appObj.optInt("iconSizeDp", 36),
                animationDurationMs = appObj.optInt("animationDurationMs", 180),
                backgroundColorHex = appObj.optString("backgroundColorHex", ConfigRules.DEFAULT_BG_HEX),
                backgroundOpacityPercent = appObj.optInt("backgroundOpacityPercent", 58),
                blurRadiusPx = appObj.optInt("blurRadiusPx", 42),
                noiseOpacityPercent = appObj.optInt("noiseOpacityPercent", 6),
                showSettingsGear = appObj.optBoolean("showSettingsGear", true)
            )
        )

        val buttonsArr = root.optJSONArray("buttons") ?: JSONArray()
        val buttons = mutableListOf<SidebarButton>()
        val seenUnique = mutableSetOf<ButtonType>()

        for (i in 0 until buttonsArr.length()) {
            val obj = buttonsArr.optJSONObject(i) ?: continue
            val type = ButtonType.fromWireName(obj.optString("type")) ?: continue
            if (type.isUnique && !seenUnique.add(type)) continue

            val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
            val label = obj.optString("label").ifBlank { type.wireName }
            buttons.add(
                SidebarButton(
                    id = id,
                    type = type,
                    label = label,
                    packageName = obj.optString("packageName").ifBlank { null },
                    activityName = obj.optString("activityName").ifBlank { null },
                    intentUri = obj.optString("intentUri").ifBlank { null },
                    iconBase64 = obj.optString("iconBase64").ifBlank { null }
                )
            )
        }

        return SidebarConfig(buttons = buttons, appearance = appearance)
    }
}
