package com.cantuccini.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigModelsTest {

    @Test
    fun roundTripJsonPreservesAllButtonTypesAndAppearance() {
        val original = SidebarConfig(
            buttons = listOf(
                SidebarButton(id = "1", type = ButtonType.ASSISTANT, label = "Gemini"),
                SidebarButton(id = "2", type = ButtonType.AI_SELECT, label = "AI Select"),
                SidebarButton(
                    id = "3",
                    type = ButtonType.APP_POPUP,
                    label = "Calc",
                    packageName = "com.sec.android.app.popupcalculator"
                ),
                SidebarButton(
                    id = "4",
                    type = ButtonType.APP_NORMAL,
                    label = "Browser",
                    packageName = "org.mozilla.firefox"
                ),
                SidebarButton(
                    id = "5",
                    type = ButtonType.ACTIVITY,
                    label = "Wi-Fi",
                    packageName = "com.android.settings",
                    activityName = "com.android.settings.Settings\$WifiSettingsActivity"
                ),
                SidebarButton(
                    id = "6",
                    type = ButtonType.SHORTCUT,
                    label = "Docs",
                    intentUri = "https://example.org",
                    iconBase64 = "AAAA"
                ),
                SidebarButton(id = "7", type = ButtonType.MEDIA_PLAY_PAUSE, label = "Play/Pause"),
                SidebarButton(id = "8", type = ButtonType.QUICK_SETTINGS, label = "Quick"),
                SidebarButton(id = "9", type = ButtonType.NOTIFICATIONS, label = "Notif")
            ),
            appearance = AppearanceConfig(
                side = SidebarSide.LEFT,
                verticalPositionPercent = 35,
                maxHeightPercent = 72,
                iconSizeDp = 40,
                animationDurationMs = 240,
                backgroundColorHex = "#3E434D",
                backgroundOpacityPercent = 64,
                blurRadiusPx = 50,
                noiseOpacityPercent = 8,
                showSettingsGear = false
            )
        )

        val json = ConfigSerializer.toJson(original)
        val decoded = ConfigSerializer.fromJson(json)
        assertEquals(original, decoded)
    }

    @Test
    fun uniqueButtonRulesEnforcedInRulesAndJsonImport() {
        val existing = listOf(
            SidebarButton(type = ButtonType.ASSISTANT, label = "Assist"),
            SidebarButton(type = ButtonType.APP_POPUP, label = "App 1", packageName = "a.b")
        )

        assertFalse(ConfigRules.canAddButton(existing, ButtonType.ASSISTANT))
        assertTrue(ConfigRules.canAddButton(existing, ButtonType.AI_SELECT))
        assertTrue(ConfigRules.canAddButton(existing, ButtonType.APP_POPUP))
        assertTrue(ConfigRules.canAddButton(existing, ButtonType.APP_NORMAL))
        assertTrue(ConfigRules.canAddButton(existing, ButtonType.ACTIVITY))
        assertTrue(ConfigRules.canAddButton(existing, ButtonType.SHORTCUT))

        // Duplicate unique buttons in imported JSON must be deduplicated
        val duplicateJson = """
            {
              "version": 1,
              "buttons": [
                {"id": "a", "type": "ai_select", "label": "AI1"},
                {"id": "b", "type": "ai_select", "label": "AI2"},
                {"id": "c", "type": "app_normal", "label": "App1", "packageName": "x.y"},
                {"id": "d", "type": "app_normal", "label": "App2", "packageName": "z.w"}
              ]
            }
        """.trimIndent()
        val imported = ConfigSerializer.fromJson(duplicateJson)
        assertEquals(3, imported.buttons.size)
        assertEquals("AI1", imported.buttons[0].label)
    }

    @Test
    fun moveButtonReordersSafely() {
        val b1 = SidebarButton(id = "1", type = ButtonType.ASSISTANT, label = "1")
        val b2 = SidebarButton(id = "2", type = ButtonType.AI_SELECT, label = "2")
        val b3 = SidebarButton(id = "3", type = ButtonType.APP_NORMAL, label = "3", packageName = "a.b")
        val list = listOf(b1, b2, b3)

        assertEquals(listOf(b2, b1, b3), ConfigRules.moveButton(list, 1, -1))
        assertEquals(listOf(b1, b3, b2), ConfigRules.moveButton(list, 1, 1))
        // Out of bounds no-op
        assertEquals(list, ConfigRules.moveButton(list, 0, -1))
        assertEquals(list, ConfigRules.moveButton(list, 2, 1))
    }

    @Test
    fun appearanceClampingAndColorHelpers() {
        val wild = AppearanceConfig(
            verticalPositionPercent = 999,
            maxHeightPercent = 5,
            iconSizeDp = 200,
            animationDurationMs = -50,
            backgroundColorHex = "invalid",
            backgroundOpacityPercent = 150,
            blurRadiusPx = 500,
            noiseOpacityPercent = 80
        )
        val clamped = ConfigRules.clampAppearance(wild)
        assertEquals(100, clamped.verticalPositionPercent)
        assertEquals(25, clamped.maxHeightPercent)
        assertEquals(56, clamped.iconSizeDp)
        assertEquals(0, clamped.animationDurationMs)
        assertEquals(ConfigRules.DEFAULT_BG_HEX, clamped.backgroundColorHex)
        assertEquals(100, clamped.backgroundOpacityPercent)
        assertEquals(120, clamped.blurRadiusPx)
        assertEquals(25, clamped.noiseOpacityPercent)

        assertEquals("#AABBCC", ConfigRules.normalizeHexColor("aabbcc"))
        assertEquals("#112233", ConfigRules.normalizeHexColor("#FF112233"))
        assertFalse(ConfigRules.isLightColor(ConfigRules.parseRgbColor("#2B2D31")))
        assertTrue(ConfigRules.isLightColor(ConfigRules.parseRgbColor("#E8EAED")))
    }
}
