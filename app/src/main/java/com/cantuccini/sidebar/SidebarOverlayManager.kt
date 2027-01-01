package com.cantuccini.sidebar

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs

object SidebarOverlayManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeRoot: SidebarRootFrame? = null
    private var activeWindowManager: WindowManager? = null
    private var activeAppearance: AppearanceConfig = AppearanceConfig()
    private var isAnimatingOut = false
    private var isLivePreviewMode = false

    fun isVisible(): Boolean = activeRoot != null

    fun isLivePreviewActive(): Boolean = activeRoot != null && isLivePreviewMode

    fun toggle(context: Context) {
        if (isVisible()) {
            hide()
        } else {
            show(context)
        }
    }

    fun show(
        context: Context,
        overrideConfig: SidebarConfig? = null,
        livePreview: Boolean = false
    ) {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) return

        val wasLivePreview = isLivePreviewMode && activeRoot != null
        // If already visible, remove immediately before re-showing (e.g., live preview refresh)
        removeImmediately()
        isLivePreviewMode = livePreview

        val config = overrideConfig ?: ConfigStore.load(appCtx)
        val appearance = ConfigRules.clampAppearance(config.appearance)
        activeAppearance = appearance

        val wm = appCtx.getSystemService(WindowManager::class.java)
        val metrics = wm.currentWindowMetrics
        val screenBounds = metrics.bounds
        val density = appCtx.resources.displayMetrics.density

        val iconPx = dp(appearance.iconSizeDp, density)
        val itemPadPx = dp(8, density)
        val buttonSlotPx = iconPx + itemPadPx * 2
        val horizontalPadPx = dp(6, density)
        val pillWidthPx = buttonSlotPx + horizontalPadPx * 2
        val cornerRadiusPx = pillWidthPx / 2f
        val edgeMarginPx = dp(8, density)
        val maxHeightPx = ((screenBounds.height() * appearance.maxHeightPercent) / 100f).toInt()
            .coerceAtLeast(buttonSlotPx + dp(16, density))

        val rgb = ConfigRules.parseRgbColor(appearance.backgroundColorHex)
        val isLight = ConfigRules.isLightColor(rgb)
        val monoTint = if (isLight) Color.argb(230, 24, 26, 30) else Color.argb(240, 255, 255, 255)
        val fillArgb = ConfigRules.argbWithOpacityPercent(
            appearance.backgroundColorHex,
            appearance.backgroundOpacityPercent
        )

        val pillBorderDrawable = PillBorderDrawable(
            cornerRadiusPx = cornerRadiusPx,
            isLightSurface = isLight,
            density = density
        )

        val root = SidebarRootFrame(
            context = appCtx,
            side = appearance.side,
            cornerRadiusPx = cornerRadiusPx,
            fillArgb = fillArgb,
            noiseOpacityPercent = appearance.noiseOpacityPercent,
            onDismissRequested = { hide() }
        ).apply {
            background = null
            foreground = pillBorderDrawable
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
                }
            }
            isFocusableInTouchMode = true
        }

        val column = LinearLayout(appCtx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(horizontalPadPx, dp(8, density), horizontalPadPx, dp(8, density))
        }

        val visibleButtons = config.buttons.filter {
            !it.type.requiresAccessibility || EditionBridge.SUPPORTS_ACCESSIBILITY
        }

        for (button in visibleButtons) {
            val btnView = createButtonView(
                context = appCtx,
                button = button,
                iconPx = iconPx,
                slotPx = buttonSlotPx,
                monoTint = monoTint,
                density = density
            ) {
                onButtonClicked(appCtx, button)
            }
            column.addView(btnView)
        }

        if (appearance.showSettingsGear) {
            if (visibleButtons.isNotEmpty()) {
                val divider = View(appCtx).apply {
                    setBackgroundColor(
                        if (isLight) Color.argb(40, 0, 0, 0) else Color.argb(48, 255, 255, 255)
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        (iconPx * 0.65f).toInt(),
                        dp(1, density).coerceAtLeast(1)
                    ).apply {
                        topMargin = dp(4, density)
                        bottomMargin = dp(4, density)
                    }
                }
                column.addView(divider)
            }
            val gearBtn = createGearView(
                context = appCtx,
                iconPx = (iconPx * 0.72f).toInt(),
                slotPx = buttonSlotPx,
                monoTint = monoTint
            ) {
                hide {
                    val intent = Intent(appCtx, SettingsActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    appCtx.startActivity(intent)
                }
            }
            column.addView(gearBtn)
        }

        val scrollView = ScrollView(appCtx).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(
                column,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        // Measure desired height so we can clamp to maxHeightPx and position cleanly
        val widthSpec = View.MeasureSpec.makeMeasureSpec(pillWidthPx, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(maxHeightPx, View.MeasureSpec.AT_MOST)
        scrollView.measure(widthSpec, heightSpec)
        val actualHeightPx = scrollView.measuredHeight.coerceAtMost(maxHeightPx)
            .coerceAtLeast(buttonSlotPx + dp(16, density))

        root.addView(
            scrollView,
            FrameLayout.LayoutParams(pillWidthPx, actualHeightPx)
        )

        val safeTopMargin = dp(24, density)
        val safeBottomMargin = dp(24, density)
        val usableRange = (screenBounds.height() - actualHeightPx - safeTopMargin - safeBottomMargin)
            .coerceAtLeast(0)
        val posY = safeTopMargin + ((usableRange * appearance.verticalPositionPercent) / 100f).toInt()

        val gravity = Gravity.TOP or if (appearance.side == SidebarSide.LEFT) {
            Gravity.START
        } else {
            Gravity.END
        }

        val semBlurSupported = appearance.blurRadiusPx > 0 && isSamsungWindowBlurSupported()
        val useFallbackBlur = appearance.blurRadiusPx > 0 && !semBlurSupported

        if (semBlurSupported) {
            root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    applySamsungWindowBlur(v, appearance.blurRadiusPx, cornerRadiusPx)
                }

                override fun onViewDetachedFromWindow(v: View) {}
            })
        }

        val baseFlags = if (livePreview) {
            // Non-focusable + non-touch-modal without WATCH_OUTSIDE_TOUCH:
            // stays open while dragging sliders in Settings and keeps SemBlurInfo intact on One UI.
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        } else {
            // FLAG_NOT_FOCUSABLE prevents stealing IME/keyboard focus from foreground apps (e.g. Termux + AI Select).
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        }

        val params = WindowManager.LayoutParams(
            pillWidthPx,
            actualHeightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            baseFlags or if (useFallbackBlur) WindowManager.LayoutParams.FLAG_BLUR_BEHIND else 0,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.gravity = gravity
            x = edgeMarginPx
            y = posY
            if (useFallbackBlur) {
                blurBehindRadius = appearance.blurRadiusPx
            }
            windowAnimations = 0
        }

        // Start off-screen for slide-in animation (skip re-sliding when updating live preview)
        val animateSlide = !wasLivePreview && appearance.animationDurationMs > 0
        val offscreenOffset = (pillWidthPx + edgeMarginPx + dp(16, density)).toFloat() *
            if (appearance.side == SidebarSide.LEFT) -1f else 1f
        if (animateSlide) {
            root.translationX = offscreenOffset
            root.alpha = 0.2f
        }

        try {
            wm.addView(root, params)
            activeRoot = root
            activeWindowManager = wm
            isAnimatingOut = false

            if (animateSlide) {
                root.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(appearance.animationDurationMs.toLong())
                    .setInterpolator(DecelerateInterpolator(1.8f))
                    .start()
            } else {
                root.translationX = 0f
                root.alpha = 1f
            }
        } catch (_: Exception) {
            activeRoot = null
            activeWindowManager = null
            isLivePreviewMode = false
        }
    }

    private fun onButtonClicked(context: Context, button: SidebarButton) {
        if (ActionExecutor.needsPreCloseDelay(button.type)) {
            // Remove overlay immediately so it never appears in Gemini / AI Select screenshots
            removeImmediately()
            mainHandler.postDelayed({
                ActionExecutor.execute(context, button)
            }, 70L)
        } else {
            hide()
            ActionExecutor.execute(context, button)
        }
    }

    fun hide(onHidden: (() -> Unit)? = null) {
        val root = activeRoot
        val wm = activeWindowManager
        if (root == null || wm == null) {
            onHidden?.invoke()
            return
        }
        if (isAnimatingOut) return
        isAnimatingOut = true

        val duration = (activeAppearance.animationDurationMs * 0.85f).toLong()
        val offscreenOffset = (root.width.coerceAtLeast(120) + 48).toFloat() *
            if (activeAppearance.side == SidebarSide.LEFT) -1f else 1f

        if (duration <= 0L) {
            removeImmediately()
            onHidden?.invoke()
            return
        }

        root.animate().cancel()
        root.animate()
            .translationX(offscreenOffset)
            .alpha(0f)
            .setDuration(duration)
            .setInterpolator(AccelerateInterpolator(1.5f))
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    removeImmediately()
                    onHidden?.invoke()
                }
            })
            .start()
    }

    fun removeImmediately() {
        val root = activeRoot
        val wm = activeWindowManager
        activeRoot = null
        activeWindowManager = null
        isAnimatingOut = false
        isLivePreviewMode = false
        if (root != null && wm != null) {
            root.animate().cancel()
            try {
                wm.removeViewImmediate(root)
            } catch (_: Exception) {
                try {
                    wm.removeView(root)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun createButtonView(
        context: Context,
        button: SidebarButton,
        iconPx: Int,
        slotPx: Int,
        monoTint: Int,
        density: Float,
        onClick: () -> Unit
    ): View {
        val container = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(slotPx, slotPx).apply {
                topMargin = dp(2, density)
                bottomMargin = dp(2, density)
            }
            isClickable = true
            isFocusable = true
            contentDescription = button.label
            val outValue = TypedValue()
            if (context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)) {
                setBackgroundResource(outValue.resourceId)
            }
            setOnClickListener { onClick() }
        }

        val iconView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val drawable = resolveButtonIcon(context, button, monoTint)
            setImageDrawable(drawable)
        }
        container.addView(
            iconView,
            FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
        )

        if (button.type == ButtonType.APP_POPUP) {
            val badgeSize = dp(13, density)
            val badge = ImageView(context).apply {
                setImageResource(R.drawable.ic_badge_popup)
            }
            container.addView(
                badge,
                FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.BOTTOM or Gravity.END).apply {
                    rightMargin = dp(4, density)
                    bottomMargin = dp(4, density)
                }
            )
        }

        return container
    }

    private fun createGearView(
        context: Context,
        iconPx: Int,
        slotPx: Int,
        monoTint: Int,
        onClick: () -> Unit
    ): View {
        val container = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(slotPx, slotPx)
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.shortcut_settings_short)
            setOnClickListener { onClick() }
        }
        val icon = ImageView(context).apply {
            val d = context.getDrawable(R.drawable.ic_btn_settings)?.mutate()
            d?.setTint(monoTint)
            setImageDrawable(d)
            alpha = 0.85f
        }
        container.addView(icon, FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER))
        return container
    }

    internal fun resolveButtonIcon(context: Context, button: SidebarButton, monoTint: Int): Drawable? {
        // Custom captured shortcut icon
        if (!button.iconBase64.isNullOrBlank()) {
            try {
                val bytes = Base64.decode(button.iconBase64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) return BitmapDrawable(context.resources, bmp)
            } catch (_: Exception) {
            }
        }

        // System / built-in monochrome icons
        val builtInRes = when (button.type) {
            ButtonType.ASSISTANT -> R.drawable.ic_btn_assistant
            ButtonType.AI_SELECT -> R.drawable.ic_btn_ai_select
            ButtonType.MEDIA_PLAY_PAUSE -> R.drawable.ic_btn_media_play_pause
            ButtonType.QUICK_SETTINGS -> R.drawable.ic_btn_quick_settings
            ButtonType.NOTIFICATIONS -> R.drawable.ic_btn_notifications
            ButtonType.SHORTCUT -> R.drawable.ic_btn_shortcut
            else -> null
        }
        if (builtInRes != null) {
            return context.getDrawable(builtInRes)?.mutate()?.apply { setTint(monoTint) }
        }

        // App or Activity icon
        val pkg = button.packageName
        if (!pkg.isNullOrBlank()) {
            try {
                if (button.type == ButtonType.ACTIVITY && !button.activityName.isNullOrBlank()) {
                    val cn = android.content.ComponentName(pkg, button.activityName)
                    return context.packageManager.getActivityIcon(cn)
                }
                return context.packageManager.getApplicationIcon(pkg)
            } catch (_: Exception) {
            }
        }

        return context.getDrawable(R.drawable.ic_btn_shortcut)?.mutate()?.apply { setTint(monoTint) }
    }

    private fun isSamsungWindowBlurSupported(): Boolean {
        return try {
            Class.forName("android.view.SemBlurInfo\$Builder")
            val semBlurInfoClass = Class.forName("android.view.SemBlurInfo")
            View::class.java.getMethod("semSetBlurInfo", semBlurInfoClass)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun applySamsungWindowBlur(view: View, radiusPx: Int, cornerRadiusPx: Float): Boolean {
        return try {
            val builderClass = Class.forName("android.view.SemBlurInfo\$Builder")
            val semBlurInfoClass = Class.forName("android.view.SemBlurInfo")
            // BLUR_MODE_WINDOW = 0 (real-time blur of content behind this overlay view)
            val builder = builderClass.getConstructor(Int::class.javaPrimitiveType).newInstance(0)
            builderClass.getMethod("setRadius", Int::class.javaPrimitiveType)
                .invoke(builder, radiusPx.coerceIn(1, 250))
            builderClass.getMethod("setBackgroundCornerRadius", Float::class.javaPrimitiveType)
                .invoke(builder, cornerRadiusPx)
            val blurInfo = builderClass.getMethod("build").invoke(builder)
            View::class.java.getMethod("semSetBlurInfo", semBlurInfoClass).invoke(view, blurInfo)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun dp(value: Int, density: Float): Int = (value * density + 0.5f).toInt()

    private class SidebarRootFrame(
        context: Context,
        private val side: SidebarSide,
        private val cornerRadiusPx: Float,
        private val fillArgb: Int,
        private val noiseOpacityPercent: Int,
        private val onDismissRequested: () -> Unit
    ) : FrameLayout(context) {

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var downRawX = 0f
        private var downRawY = 0f
        private var draggingHorizontal = false
        private val surfaceRect = RectF()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillArgb
        }
        private val noisePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = BitmapShader(
                BlurPillDrawable.getNoiseTile(),
                Shader.TileMode.REPEAT,
                Shader.TileMode.REPEAT
            )
            alpha = ((noiseOpacityPercent.coerceIn(0, 25) * 255) / 100).coerceIn(0, 255)
        }

        override fun dispatchDraw(canvas: Canvas) {
            // Draw translucent background tint + grain noise above SemBlurInfo's live blur and below child icons
            if (width > 0 && height > 0) {
                surfaceRect.set(0f, 0f, width.toFloat(), height.toFloat())
                canvas.drawRoundRect(surfaceRect, cornerRadiusPx, cornerRadiusPx, fillPaint)
                if (noiseOpacityPercent > 0) {
                    canvas.drawRoundRect(surfaceRect, cornerRadiusPx, cornerRadiusPx, noisePaint)
                }
            }
            super.dispatchDraw(canvas)
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                onDismissRequested()
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                onDismissRequested()
                return true
            }
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                if (ev.x < 0f || ev.x > width || ev.y < 0f || ev.y > height) {
                    onDismissRequested()
                    return true
                }
            }
            return super.dispatchTouchEvent(ev)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                onDismissRequested()
                return true
            }
            return handleSwipeEvent(event) || super.onTouchEvent(event)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    draggingHorizontal = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.2f) {
                        val towardEdge = (side == SidebarSide.RIGHT && dx > 0) ||
                            (side == SidebarSide.LEFT && dx < 0)
                        if (towardEdge) {
                            draggingHorizontal = true
                            return true
                        }
                    }
                }
            }
            return super.onInterceptTouchEvent(ev)
        }

        private fun handleSwipeEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (draggingHorizontal) {
                        val dx = ev.rawX - downRawX
                        val clampedDx = if (side == SidebarSide.RIGHT) {
                            dx.coerceAtLeast(0f)
                        } else {
                            dx.coerceAtMost(0f)
                        }
                        translationX = clampedDx
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (draggingHorizontal) {
                        draggingHorizontal = false
                        if (abs(translationX) > width * 0.35f) {
                            onDismissRequested()
                        } else {
                            animate().translationX(0f).setDuration(120).start()
                        }
                        return true
                    }
                }
            }
            return false
        }
    }
}
