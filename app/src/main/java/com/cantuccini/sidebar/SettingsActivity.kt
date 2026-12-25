package com.cantuccini.sidebar

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream

class SettingsActivity : Activity() {

    private lateinit var config: SidebarConfig
    private lateinit var overlayStatusText: TextView
    private var accessibilityStatusText: TextView? = null
    private lateinit var buttonsListContainer: LinearLayout
    private lateinit var appearanceContainer: LinearLayout
    private lateinit var hexInput: EditText
    private var livePreviewSwitch: Switch? = null

    private var density: Float = 1f
    private var overlayPromptShown: Boolean = false
    private var overlayPromptDialog: AlertDialog? = null
    private var livePreviewEnabled: Boolean = false
    private val previewHandler = Handler(Looper.getMainLooper())
    private val previewRefreshRunnable = Runnable {
        if (livePreviewEnabled && Settings.canDrawOverlays(this)) {
            SidebarOverlayManager.show(applicationContext, config, livePreview = true)
        }
    }

    private data class CoffeePalette(
        val bg: Int,
        val cardBg: Int,
        val cardBorder: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val accent: Int,
        val accentText: Int,
        val buttonBg: Int,
        val buttonBorder: Int,
        val buttonText: Int,
        val trackOff: Int
    )

    private lateinit var palette: CoffeePalette

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        density = resources.displayMetrics.density
        palette = buildCoffeePalette(isNightMode())
        config = ConfigStore.load(this)
        if (ConfigStore.isFirstRun(this)) {
            ConfigStore.save(this, config)
        }
        applySystemBarColors()
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        checkAndPromptOverlayPermission()
    }

    override fun onPause() {
        previewHandler.removeCallbacks(previewRefreshRunnable)
        if (livePreviewEnabled) {
            livePreviewEnabled = false
            livePreviewSwitch?.isChecked = false
            SidebarOverlayManager.removeImmediately()
        }
        super.onPause()
    }

    override fun onDestroy() {
        previewHandler.removeCallbacks(previewRefreshRunnable)
        overlayPromptDialog?.dismiss()
        overlayPromptDialog = null
        super.onDestroy()
    }

    private fun buildCoffeePalette(dark: Boolean): CoffeePalette {
        return if (dark) {
            CoffeePalette(
                bg = Color.parseColor("#1B120C"),
                cardBg = Color.parseColor("#2A1C13"),
                cardBorder = Color.parseColor("#473022"),
                textPrimary = Color.parseColor("#F5EDE0"),
                textSecondary = Color.parseColor("#C7B49E"),
                accent = Color.parseColor("#D89652"),
                accentText = Color.parseColor("#221209"),
                buttonBg = Color.parseColor("#3B2619"),
                buttonBorder = Color.parseColor("#5C3D29"),
                buttonText = Color.parseColor("#F5EDE0"),
                trackOff = Color.parseColor("#523A2B")
            )
        } else {
            CoffeePalette(
                bg = Color.parseColor("#F7F1E7"),
                cardBg = Color.parseColor("#EFE4D4"),
                cardBorder = Color.parseColor("#DCCAB3"),
                textPrimary = Color.parseColor("#2C180E"),
                textSecondary = Color.parseColor("#6D4E3A"),
                accent = Color.parseColor("#B86D2B"),
                accentText = Color.parseColor("#FFFBF4"),
                buttonBg = Color.parseColor("#E3D3BD"),
                buttonBorder = Color.parseColor("#CBB497"),
                buttonText = Color.parseColor("#2C180E"),
                trackOff = Color.parseColor("#CBB8A2")
            )
        }
    }

    private fun applySystemBarColors() {
        window.decorView.setBackgroundColor(palette.bg)
        @Suppress("DEPRECATION")
        window.statusBarColor = palette.bg
        @Suppress("DEPRECATION")
        window.navigationBarColor = palette.bg
        val insetsController = window.insetsController
        if (insetsController != null) {
            val lightFlags = if (isNightMode()) {
                0
            } else {
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            }
            insetsController.setSystemBarsAppearance(
                lightFlags,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        }
    }

    private fun stylePrimaryButton(btn: Button) {
        btn.setTextColor(palette.accentText)
        btn.setTypeface(null, Typeface.BOLD)
        btn.background = GradientDrawable().apply {
            setColor(palette.accent)
            cornerRadius = dp(10).toFloat()
        }
        btn.setPadding(dp(14), dp(10), dp(14), dp(10))
    }

    private fun styleSecondaryButton(btn: Button) {
        btn.setTextColor(palette.buttonText)
        btn.background = GradientDrawable().apply {
            setColor(palette.buttonBg)
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), palette.buttonBorder)
        }
        btn.setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    private fun styleSwitch(sw: Switch) {
        sw.setTextColor(palette.textPrimary)
        val thumbStates = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(palette.accent, palette.textSecondary)
        )
        val trackStates = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.argb(140, Color.red(palette.accent), Color.green(palette.accent), Color.blue(palette.accent)), palette.trackOff)
        )
        sw.thumbTintList = thumbStates
        sw.trackTintList = trackStates
    }

    private fun styleSeekBar(sb: SeekBar) {
        val accentTint = ColorStateList.valueOf(palette.accent)
        sb.progressTintList = accentTint
        sb.thumbTintList = accentTint
        sb.progressBackgroundTintList = ColorStateList.valueOf(palette.trackOff)
    }

    private fun styleEditText(et: EditText) {
        et.setTextColor(palette.textPrimary)
        et.setHintTextColor(palette.textSecondary)
        et.backgroundTintList = ColorStateList.valueOf(palette.accent)
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(palette.bg)
        }

        val baseHorizontalPad = dp(16)
        val baseTopPad = dp(16)
        val baseBottomPad = dp(36)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(baseHorizontalPad, baseTopPad, baseHorizontalPad, baseBottomPad)
        }
        scroll.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            root.setPadding(
                baseHorizontalPad + bars.left,
                baseTopPad + bars.top,
                baseHorizontalPad + bars.right,
                baseBottomPad + bars.bottom
            )
            insets
        }

        // Header
        root.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
            setTextColor(palette.textPrimary)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(4))
        })

        // Section 1: Permissions (left status text + right graphic configure button)
        root.addView(sectionHeader(getString(R.string.section_permissions)))
        overlayStatusText = TextView(this).apply {
            textSize = 14f
            setTextColor(palette.textPrimary)
        }
        root.addView(
            createPermissionRow(
                statusView = overlayStatusText,
                contentDesc = getString(R.string.perm_overlay_cd)
            ) { openOverlayPermissionSettings() }
        )

        if (EditionBridge.SUPPORTS_ACCESSIBILITY) {
            accessibilityStatusText = TextView(this).apply {
                textSize = 14f
                setTextColor(palette.textPrimary)
            }
            root.addView(
                createPermissionRow(
                    statusView = accessibilityStatusText!!,
                    contentDesc = getString(R.string.perm_a11y_cd)
                ) {
                    try {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    } catch (_: Exception) {
                        toast(getString(R.string.toast_a11y_open_failed))
                    }
                }
            )
        }

        // Section 2: Buttons
        root.addView(sectionHeader(getString(R.string.section_buttons)))
        buttonsListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(buttonsListContainer)
        root.addView(Button(this).apply {
            text = getString(R.string.btn_add)
            stylePrimaryButton(this)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            setOnClickListener { showAddButtonTypeDialog() }
        })

        // Section 3: Appearance
        root.addView(sectionHeader(getString(R.string.section_appearance)))
        appearanceContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(appearanceContainer)

        // Section 4: Local JSON Backup
        root.addView(sectionHeader(getString(R.string.section_backup)))
        val backupRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        backupRow.addView(Button(this).apply {
            text = getString(R.string.btn_export_json)
            styleSecondaryButton(this)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { launchExportJson() }
        })
        backupRow.addView(Button(this).apply {
            text = getString(R.string.btn_import_json)
            styleSecondaryButton(this)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(6)
            }
            setOnClickListener { launchImportJson() }
        })
        root.addView(backupRow)

        // Footer: Version & Flavor indicator
        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (_: Exception) {
            "?"
        }
        root.addView(TextView(this).apply {
            text = "Cantuccini Sidebar v$versionName (${EditionBridge.EDITION_NAME})"
            textSize = 12f
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(24), 0, dp(8))
        })

        scroll.addView(root)
        setContentView(scroll)

        refreshPermissionStatus()
        renderButtonsList()
        renderAppearanceControls()
    }

    private fun refreshPermissionStatus() {
        val overlayOk = Settings.canDrawOverlays(this)
        if (overlayOk) {
            overlayPromptShown = false
            overlayPromptDialog?.dismiss()
            overlayPromptDialog = null
        }
        overlayStatusText.text = if (overlayOk) {
            getString(R.string.perm_overlay_ok)
        } else {
            getString(R.string.perm_overlay_pending)
        }
        if (EditionBridge.SUPPORTS_ACCESSIBILITY) {
            val a11yOk = EditionBridge.isAccessibilityRunning()
            accessibilityStatusText?.text = if (a11yOk) {
                getString(R.string.perm_a11y_ok)
            } else {
                getString(R.string.perm_a11y_inactive)
            }
        }
    }

    private fun checkAndPromptOverlayPermission() {
        if (Settings.canDrawOverlays(this) || overlayPromptShown) return
        overlayPromptShown = true
        overlayPromptDialog?.dismiss()
        overlayPromptDialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.perm_dialog_title))
            .setMessage(getString(R.string.perm_dialog_message))
            .setPositiveButton(getString(R.string.perm_dialog_grant)) { _, _ ->
                openOverlayPermissionSettings()
            }
            .setNegativeButton(getString(R.string.perm_dialog_later), null)
            .show()
    }

    private fun openOverlayPermissionSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (_: Exception) {
            toast(getString(R.string.toast_overlay_manual))
        }
    }

    private fun saveAndRefreshPreview() {
        config = config.copy(appearance = ConfigRules.clampAppearance(config.appearance))
        ConfigStore.save(this, config)
        if (livePreviewEnabled && Settings.canDrawOverlays(this)) {
            // Debounce slightly so One UI's SemBlurInfo compositor updates cleanly while dragging sliders
            previewHandler.removeCallbacks(previewRefreshRunnable)
            previewHandler.postDelayed(previewRefreshRunnable, 55L)
        } else if (SidebarOverlayManager.isVisible()) {
            SidebarOverlayManager.show(applicationContext, config, livePreview = false)
        }
    }

    private fun isNightMode(): Boolean {
        val mode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun uiMonoTint(): Int = palette.textPrimary

    private fun createPermissionRow(
        statusView: TextView,
        contentDesc: String,
        onClick: () -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
            background = GradientDrawable().apply {
                setColor(palette.cardBg)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), palette.cardBorder)
            }
        }

        statusView.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        row.addView(statusView)

        val configBtn = ImageButton(this).apply {
            val d = getDrawable(R.drawable.ic_btn_settings)?.mutate()
            d?.setTint(palette.accentText)
            setImageDrawable(d)
            contentDescription = contentDesc
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            background = GradientDrawable().apply {
                setColor(palette.accent)
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                leftMargin = dp(8)
            }
            setOnClickListener { onClick() }
        }
        row.addView(configBtn)
        return row
    }

    // ---- Buttons Management ----

    private fun renderButtonsList() {
        buttonsListContainer.removeAllViews()
        if (config.buttons.isEmpty()) {
            buttonsListContainer.addView(TextView(this).apply {
                text = getString(R.string.buttons_empty)
                setTextColor(palette.textSecondary)
                setPadding(0, dp(6), 0, dp(8))
            })
            return
        }

        val monoTint = uiMonoTint()

        config.buttons.forEachIndexed { index, btn ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(4)
                    bottomMargin = dp(4)
                }
                background = GradientDrawable().apply {
                    setColor(palette.cardBg)
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), palette.cardBorder)
                }
            }

            // Top row: Icon on the left + label & subtitle
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener { showEditButtonDialog(index, btn) }
            }

            val iconView = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(SidebarOverlayManager.resolveButtonIcon(this@SettingsActivity, btn, monoTint))
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                    rightMargin = dp(12)
                }
            }
            headerRow.addView(iconView)

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = btn.label
                textSize = 15f
                setTextColor(palette.textPrimary)
                setTypeface(null, Typeface.BOLD)
            })
            textCol.addView(TextView(this).apply {
                text = buttonSubtitle(btn)
                textSize = 12f
                setTextColor(palette.textSecondary)
            })
            headerRow.addView(textCol)
            card.addView(headerRow)

            // Action row: comfortable, larger touch targets for reorder, test, remove
            val actionsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, dp(8), 0, 0)
            }
            actionsRow.addView(actionButton("↑", index > 0) {
                config = config.copy(buttons = ConfigRules.moveButton(config.buttons, index, -1))
                saveAndRefreshPreview()
                renderButtonsList()
            })
            actionsRow.addView(actionButton("↓", index < config.buttons.lastIndex) {
                config = config.copy(buttons = ConfigRules.moveButton(config.buttons, index, 1))
                saveAndRefreshPreview()
                renderButtonsList()
            })
            actionsRow.addView(actionButton("▶", true) {
                ActionExecutor.execute(this, btn)
            })
            actionsRow.addView(actionButton("✕", true) {
                val updated = config.buttons.toMutableList().apply { removeAt(index) }
                config = config.copy(buttons = updated)
                saveAndRefreshPreview()
                renderButtonsList()
            })
            card.addView(actionsRow)

            buttonsListContainer.addView(card)
        }
    }

    private fun actionButton(label: String, enabled: Boolean, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.35f
            styleSecondaryButton(this)
            minWidth = dp(48)
            minimumWidth = dp(48)
            minHeight = dp(42)
            minimumHeight = dp(42)
            setPadding(dp(12), dp(4), dp(12), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(42)
            ).apply {
                leftMargin = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun buttonSubtitle(btn: SidebarButton): String {
        return when (btn.type) {
            ButtonType.ASSISTANT -> getString(R.string.type_assistant)
            ButtonType.AI_SELECT -> getString(R.string.type_ai_select)
            ButtonType.APP_POPUP -> "${getString(R.string.type_app_popup)} • ${btn.packageName.orEmpty()}"
            ButtonType.APP_NORMAL -> "${getString(R.string.type_app_normal)} • ${btn.packageName.orEmpty()}"
            ButtonType.ACTIVITY -> "${getString(R.string.type_activity)} • ${btn.activityName?.substringAfterLast('.').orEmpty()}"
            ButtonType.SHORTCUT -> "${getString(R.string.type_shortcut)} • ${btn.intentUri?.take(36).orEmpty()}"
            ButtonType.MEDIA_PLAY_PAUSE -> getString(R.string.type_media_play_pause)
            ButtonType.QUICK_SETTINGS -> getString(R.string.type_quick_settings)
            ButtonType.NOTIFICATIONS -> getString(R.string.type_notifications)
        }
    }

    private fun showEditButtonDialog(index: Int, btn: SidebarButton) {
        val input = EditText(this).apply {
            setText(btn.label)
            hint = getString(R.string.hint_button_name)
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_edit_button))
            .setMessage(buttonSubtitle(btn))
            .setView(input)
            .setPositiveButton(getString(R.string.action_save)) { _, _ ->
                val newLabel = input.text.toString().trim().ifBlank { btn.label }
                val updated = config.buttons.toMutableList()
                updated[index] = btn.copy(label = newLabel)
                config = config.copy(buttons = updated)
                saveAndRefreshPreview()
                renderButtonsList()
            }
            .setNeutralButton(getString(R.string.action_test)) { _, _ ->
                ActionExecutor.execute(this, btn)
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun showAddButtonTypeDialog() {
        val allTypes = buildList {
            add(ButtonType.ASSISTANT to getString(R.string.menu_type_assistant))
            add(ButtonType.AI_SELECT to getString(R.string.menu_type_ai_select))
            add(ButtonType.APP_POPUP to getString(R.string.menu_type_app_popup))
            add(ButtonType.APP_NORMAL to getString(R.string.menu_type_app_normal))
            add(ButtonType.ACTIVITY to getString(R.string.menu_type_activity))
            add(ButtonType.SHORTCUT to getString(R.string.menu_type_shortcut))
            add(ButtonType.MEDIA_PLAY_PAUSE to getString(R.string.menu_type_media_play_pause))
            if (EditionBridge.SUPPORTS_ACCESSIBILITY) {
                add(ButtonType.QUICK_SETTINGS to getString(R.string.menu_type_quick_settings))
                add(ButtonType.NOTIFICATIONS to getString(R.string.menu_type_notifications))
            }
        }

        val addedSuffix = getString(R.string.already_added_suffix)
        val displayLabels = allTypes.map { (type, title) ->
            if (!ConfigRules.canAddButton(config.buttons, type)) "$title $addedSuffix" else title
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_add_button))
            .setItems(displayLabels) { _, which ->
                val (type, _) = allTypes[which]
                if (!ConfigRules.canAddButton(config.buttons, type)) {
                    toast(getString(R.string.toast_unique_button))
                    return@setItems
                }
                when (type) {
                    ButtonType.ASSISTANT -> addButton(SidebarButton(type = type, label = getString(R.string.type_assistant)))
                    ButtonType.AI_SELECT -> addButton(SidebarButton(type = type, label = "AI Select"))
                    ButtonType.MEDIA_PLAY_PAUSE -> addButton(SidebarButton(type = type, label = getString(R.string.type_media_play_pause)))
                    ButtonType.QUICK_SETTINGS -> addButton(SidebarButton(type = type, label = getString(R.string.type_quick_settings)))
                    ButtonType.NOTIFICATIONS -> addButton(SidebarButton(type = type, label = getString(R.string.type_notifications)))
                    ButtonType.APP_POPUP -> showAppPickerDialog(forPopup = true, forActivity = false)
                    ButtonType.APP_NORMAL -> showAppPickerDialog(forPopup = false, forActivity = false)
                    ButtonType.ACTIVITY -> showAppPickerDialog(forPopup = false, forActivity = true)
                    ButtonType.SHORTCUT -> showShortcutChoiceDialog()
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun addButton(btn: SidebarButton) {
        if (!ConfigRules.canAddButton(config.buttons, btn.type)) {
            toast(getString(R.string.toast_unique_button))
            return
        }
        config = config.copy(buttons = config.buttons + btn)
        saveAndRefreshPreview()
        renderButtonsList()
    }

    private data class AppItem(val label: String, val packageName: String)

    private fun showAppPickerDialog(forPopup: Boolean, forActivity: Boolean) {
        val pm = packageManager
        val apps = if (forActivity) {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .map { AppItem(pm.getApplicationLabel(it).toString(), it.packageName) }
                .sortedBy { it.label.lowercase() }
        } else {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(mainIntent, 0)
                .map {
                    AppItem(
                        it.loadLabel(pm).toString(),
                        it.activityInfo.packageName
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }

        showSearchableListDialog(
            title = when {
                forActivity -> getString(R.string.picker_app_activity)
                forPopup -> getString(R.string.picker_app_popup)
                else -> getString(R.string.picker_app_normal)
            },
            items = apps,
            labelOf = { "${it.label}\n${it.packageName}" }
        ) { chosen ->
            if (forActivity) {
                showExportedActivityPicker(chosen.packageName, chosen.label)
            } else {
                val type = if (forPopup) ButtonType.APP_POPUP else ButtonType.APP_NORMAL
                addButton(
                    SidebarButton(
                        type = type,
                        label = chosen.label,
                        packageName = chosen.packageName
                    )
                )
            }
        }
    }

    private fun showExportedActivityPicker(packageName: String, appLabel: String) {
        val activities = try {
            val pkgInfo = packageManager.getPackageInfo(
                packageName,
                PackageManager.GET_ACTIVITIES
            )
            (pkgInfo.activities ?: emptyArray())
                .filter { it.exported && it.enabled }
                .map { it.name }
                .sorted()
        } catch (_: Exception) {
            emptyList()
        }

        if (activities.isEmpty()) {
            toast(getString(R.string.toast_no_exported_activities, appLabel))
            return
        }

        showSearchableListDialog(
            title = getString(R.string.picker_activities_title, appLabel),
            items = activities,
            labelOf = { it.removePrefix(packageName).ifBlank { it } }
        ) { activityName ->
            val shortName = activityName.substringAfterLast('.')
            val candidate = SidebarButton(
                type = ButtonType.ACTIVITY,
                label = "$appLabel ($shortName)",
                packageName = packageName,
                activityName = activityName
            )
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_confirm_activity))
                .setMessage("$packageName\n$activityName")
                .setPositiveButton(getString(R.string.action_save)) { _, _ -> addButton(candidate) }
                .setNeutralButton(getString(R.string.action_test)) { _, _ ->
                    ActionExecutor.launchActivity(this, packageName, activityName)
                }
                .setNegativeButton(getString(R.string.action_cancel), null)
                .show()
        }
    }

    private fun showShortcutChoiceDialog() {
        val options = arrayOf(
            getString(R.string.shortcut_opt_provider),
            getString(R.string.shortcut_opt_manual)
        )
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_add_shortcut))
            .setItems(options) { _, which ->
                if (which == 0) {
                    showCreateShortcutProviderPicker()
                } else {
                    showManualIntentDialog()
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun showCreateShortcutProviderPicker() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_CREATE_SHORTCUT)
        val providers = pm.queryIntentActivities(intent, 0)
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

        if (providers.isEmpty()) {
            toast(getString(R.string.toast_no_shortcut_providers))
            showManualIntentDialog()
            return
        }

        showSearchableListDialog(
            title = getString(R.string.picker_shortcut_provider),
            items = providers,
            labelOf = { "${it.loadLabel(pm)}\n${it.activityInfo.packageName}" }
        ) { resolveInfo ->
            val createIntent = Intent(Intent.ACTION_CREATE_SHORTCUT).apply {
                setClassName(resolveInfo.activityInfo.packageName, resolveInfo.activityInfo.name)
            }
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(createIntent, REQ_CREATE_SHORTCUT)
            } catch (_: Exception) {
                toast(getString(R.string.toast_shortcut_provider_failed))
            }
        }
    }

    private fun showManualIntentDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(4))
        }
        val labelEdit = EditText(this).apply {
            hint = getString(R.string.hint_shortcut_name)
        }
        val uriEdit = EditText(this).apply {
            hint = getString(R.string.hint_shortcut_uri)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        container.addView(labelEdit)
        container.addView(uriEdit)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_manual_shortcut))
            .setView(container)
            .setPositiveButton(getString(R.string.action_save)) { _, _ ->
                val uri = uriEdit.text.toString().trim()
                if (uri.isBlank()) {
                    toast(getString(R.string.toast_enter_valid_uri))
                    return@setPositiveButton
                }
                val label = labelEdit.text.toString().trim().ifBlank { getString(R.string.type_shortcut) }
                addButton(SidebarButton(type = ButtonType.SHORTCUT, label = label, intentUri = uri))
            }
            .setNeutralButton(getString(R.string.action_test)) { _, _ ->
                val uri = uriEdit.text.toString().trim()
                if (uri.isNotBlank()) {
                    ActionExecutor.launchShortcut(this, uri)
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun <T> showSearchableListDialog(
        title: String,
        items: List<T>,
        labelOf: (T) -> String,
        onSelected: (T) -> Unit
    ) {
        val dialogLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val searchInput = EditText(this).apply {
            hint = getString(R.string.hint_search)
        }
        dialogLayout.addView(searchInput)

        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(360)
            )
            addView(listContainer)
        }
        dialogLayout.addView(scroll)

        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(dialogLayout)
            .setNegativeButton(getString(R.string.action_cancel), null)
            .create()

        fun populate(query: String) {
            listContainer.removeAllViews()
            val q = query.trim().lowercase()
            val filtered = if (q.isEmpty()) items else items.filter { labelOf(it).lowercase().contains(q) }
            val shown = filtered.take(150)
            for (item in shown) {
                listContainer.addView(TextView(this).apply {
                    text = labelOf(item)
                    textSize = 14f
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                    setOnClickListener {
                        dialog.dismiss()
                        onSelected(item)
                    }
                })
            }
            if (filtered.size > shown.size) {
                listContainer.addView(TextView(this).apply {
                    text = getString(R.string.search_truncated, shown.size, filtered.size)
                    textSize = 12f
                    alpha = 0.65f
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                })
            }
        }

        populate("")
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                populate(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        dialog.show()
    }

    // ---- Appearance Controls ----

    private fun renderAppearanceControls() {
        appearanceContainer.removeAllViews()
        val a = config.appearance

        // Live preview toggle: keeps sidebar open while adjusting sliders
        val previewToggle = Switch(this).apply {
            text = getString(R.string.toggle_live_preview)
            isChecked = livePreviewEnabled
            styleSwitch(this)
            setPadding(0, dp(4), 0, dp(10))
            setOnCheckedChangeListener { _, checked ->
                if (checked && !Settings.canDrawOverlays(this@SettingsActivity)) {
                    isChecked = false
                    toast(getString(R.string.toast_grant_overlay_first))
                    openOverlayPermissionSettings()
                    return@setOnCheckedChangeListener
                }
                livePreviewEnabled = checked
                previewHandler.removeCallbacks(previewRefreshRunnable)
                if (checked) {
                    SidebarOverlayManager.show(applicationContext, config, livePreview = true)
                } else {
                    SidebarOverlayManager.removeImmediately()
                }
            }
        }
        livePreviewSwitch = previewToggle
        appearanceContainer.addView(previewToggle)

        // Side selector
        appearanceContainer.addView(TextView(this).apply {
            text = getString(R.string.label_side)
            textSize = 14f
            setTextColor(palette.textPrimary)
            setPadding(0, dp(4), 0, dp(2))
        })
        val radioGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
        }
        val radioTint = ColorStateList.valueOf(palette.accent)
        val rbLeft = RadioButton(this).apply {
            id = View.generateViewId()
            text = getString(R.string.side_left)
            setTextColor(palette.textPrimary)
            buttonTintList = radioTint
            isChecked = a.side == SidebarSide.LEFT
        }
        val rbRight = RadioButton(this).apply {
            id = View.generateViewId()
            text = getString(R.string.side_right)
            setTextColor(palette.textPrimary)
            buttonTintList = radioTint
            isChecked = a.side == SidebarSide.RIGHT
        }
        radioGroup.addView(rbLeft)
        radioGroup.addView(rbRight)
        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            val newSide = if (checkedId == rbLeft.id) SidebarSide.LEFT else SidebarSide.RIGHT
            config = config.copy(appearance = config.appearance.copy(side = newSide))
            saveAndRefreshPreview()
        }
        appearanceContainer.addView(radioGroup)

        // Sliders
        addSlider(getString(R.string.slider_vertical_pos), a.verticalPositionPercent, 0, 100, "%") { v ->
            config = config.copy(appearance = config.appearance.copy(verticalPositionPercent = v))
            saveAndRefreshPreview()
        }
        addSlider(getString(R.string.slider_max_height), a.maxHeightPercent, 25, 95, "%") { v ->
            config = config.copy(appearance = config.appearance.copy(maxHeightPercent = v))
            saveAndRefreshPreview()
        }
        addSlider(getString(R.string.slider_icon_size), a.iconSizeDp, 24, 56, "dp") { v ->
            config = config.copy(appearance = config.appearance.copy(iconSizeDp = v))
            saveAndRefreshPreview()
        }
        addSlider(getString(R.string.slider_anim_duration), a.animationDurationMs, 0, 800, "ms") { v ->
            config = config.copy(appearance = config.appearance.copy(animationDurationMs = v))
            saveAndRefreshPreview()
        }

        // Background color presets + hex
        appearanceContainer.addView(TextView(this).apply {
            text = getString(R.string.label_bg_color)
            textSize = 14f
            setTextColor(palette.textPrimary)
            setPadding(0, dp(10), 0, dp(4))
        })
        val presets = listOf(
            getString(R.string.preset_graphite) to "#2B2D31",
            getString(R.string.preset_charcoal) to "#18191C",
            getString(R.string.preset_slate) to "#3E434D",
            getString(R.string.preset_mist) to "#E8EAED",
            getString(R.string.preset_black) to "#0B0C0E"
        )
        val presetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        for ((name, hex) in presets) {
            val rgb = ConfigRules.parseRgbColor(hex)
            val isLight = ConfigRules.isLightColor(rgb)
            val chip = Button(this).apply {
                text = name
                textSize = 11f
                setTextColor(if (isLight) Color.BLACK else Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(0xFF000000.toInt() or rgb)
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(1), Color.GRAY)
                }
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(8), dp(4), dp(8), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    rightMargin = dp(4)
                }
                setOnClickListener {
                    hexInput.setText(hex)
                    config = config.copy(appearance = config.appearance.copy(backgroundColorHex = hex))
                    saveAndRefreshPreview()
                }
            }
            presetsRow.addView(chip)
        }
        appearanceContainer.addView(presetsRow)

        val hexRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(4))
        }
        hexInput = EditText(this).apply {
            setText(a.backgroundColorHex)
            hint = "#2B2D31"
            styleEditText(this)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val applyHexBtn = Button(this).apply {
            text = getString(R.string.btn_apply_color)
            styleSecondaryButton(this)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(8)
            }
            setOnClickListener {
                val normalized = ConfigRules.normalizeHexColor(hexInput.text.toString())
                hexInput.setText(normalized)
                config = config.copy(appearance = config.appearance.copy(backgroundColorHex = normalized))
                saveAndRefreshPreview()
            }
        }
        hexRow.addView(hexInput)
        hexRow.addView(applyHexBtn)
        appearanceContainer.addView(hexRow)

        addSlider(getString(R.string.slider_opacity), a.backgroundOpacityPercent, 10, 100, "%") { v ->
            config = config.copy(appearance = config.appearance.copy(backgroundOpacityPercent = v))
            saveAndRefreshPreview()
        }
        addSlider(getString(R.string.slider_blur), a.blurRadiusPx, 0, 120, "px") { v ->
            config = config.copy(appearance = config.appearance.copy(blurRadiusPx = v))
            saveAndRefreshPreview()
        }
        addSlider(getString(R.string.slider_noise), a.noiseOpacityPercent, 0, 25, "%") { v ->
            config = config.copy(appearance = config.appearance.copy(noiseOpacityPercent = v))
            saveAndRefreshPreview()
        }

        // Settings gear toggle
        val gearSwitch = Switch(this).apply {
            text = getString(R.string.toggle_settings_gear)
            isChecked = a.showSettingsGear
            styleSwitch(this)
            setPadding(0, dp(10), 0, dp(6))
            setOnCheckedChangeListener { _, checked ->
                config = config.copy(appearance = config.appearance.copy(showSettingsGear = checked))
                saveAndRefreshPreview()
            }
        }
        appearanceContainer.addView(gearSwitch)
    }

    private fun addSlider(
        label: String,
        currentValue: Int,
        min: Int,
        max: Int,
        unit: String,
        onChanged: (Int) -> Unit
    ) {
        val titleView = TextView(this).apply {
            text = "$label: $currentValue$unit"
            textSize = 14f
            setTextColor(palette.textPrimary)
            setPadding(0, dp(8), 0, dp(2))
        }
        val seekBar = SeekBar(this).apply {
            this.max = max - min
            progress = (currentValue - min).coerceIn(0, max - min)
            styleSeekBar(this)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = min + progress
                    titleView.text = "$label: $value$unit"
                    if (fromUser) onChanged(value)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        appearanceContainer.addView(titleView)
        appearanceContainer.addView(seekBar)
    }

    // ---- Export / Import JSON & Shortcut Activity Results ----

    private fun launchExportJson() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "cantuccini-sidebar-backup.json")
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQ_EXPORT_JSON)
    }

    private fun launchImportJson() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQ_IMPORT_JSON)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return

        when (requestCode) {
            REQ_CREATE_SHORTCUT -> handleShortcutResult(data)
            REQ_EXPORT_JSON -> data.data?.let { writeJsonToUri(it) }
            REQ_IMPORT_JSON -> data.data?.let { readJsonFromUri(it) }
        }
    }

    @Suppress("DEPRECATION")
    private fun handleShortcutResult(data: Intent) {
        val shortcutIntent = data.getParcelableExtra<Intent>(Intent.EXTRA_SHORTCUT_INTENT)
        if (shortcutIntent == null) {
            toast(getString(R.string.toast_invalid_shortcut))
            return
        }
        val name = data.getStringExtra(Intent.EXTRA_SHORTCUT_NAME)?.trim().orEmpty()
            .ifBlank { getString(R.string.type_shortcut) }
        val intentUri = shortcutIntent.toUri(Intent.URI_INTENT_SCHEME)

        var iconBase64: String? = null
        val iconBmp = data.getParcelableExtra<Bitmap>(Intent.EXTRA_SHORTCUT_ICON)
        if (iconBmp != null) {
            iconBase64 = bitmapToBase64(iconBmp)
        } else {
            val iconRes = data.getParcelableExtra<Intent.ShortcutIconResource>(
                Intent.EXTRA_SHORTCUT_ICON_RESOURCE
            )
            if (iconRes != null) {
                try {
                    val res = packageManager.getResourcesForApplication(iconRes.packageName)
                    val id = res.getIdentifier(iconRes.resourceName, null, null)
                    if (id != 0) {
                        val drawable = res.getDrawable(id, null)
                        iconBase64 = drawableToBase64(drawable)
                    }
                } catch (_: Exception) {
                }
            }
        }

        addButton(
            SidebarButton(
                type = ButtonType.SHORTCUT,
                label = name,
                intentUri = intentUri,
                iconBase64 = iconBase64
            )
        )
        toast(getString(R.string.toast_shortcut_added, name))
    }

    private fun writeJsonToUri(uri: Uri) {
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(ConfigSerializer.toJson(config).toByteArray(Charsets.UTF_8))
            }
            toast(getString(R.string.toast_export_ok))
        } catch (_: Exception) {
            toast(getString(R.string.toast_export_error))
        }
    }

    private fun readJsonFromUri(uri: Uri) {
        try {
            val raw = contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: return
            config = ConfigSerializer.fromJson(raw)
            saveAndRefreshPreview()
            renderButtonsList()
            renderAppearanceControls()
            toast(getString(R.string.toast_import_ok))
        } catch (_: Exception) {
            toast(getString(R.string.toast_import_invalid))
        }
    }

    private fun bitmapToBase64(bmp: Bitmap): String {
        val scaled = Bitmap.createScaledBitmap(bmp, 96, 96, true)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 90, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun drawableToBase64(drawable: Drawable): String {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return bitmapToBase64(drawable.bitmap)
        }
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmapToBase64(bmp)
    }

    private fun sectionHeader(title: String): TextView {
        return TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(palette.accent)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(20), 0, dp(6))
        }
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val REQ_CREATE_SHORTCUT = 1001
        private const val REQ_EXPORT_JSON = 1002
        private const val REQ_IMPORT_JSON = 1003
    }
}
