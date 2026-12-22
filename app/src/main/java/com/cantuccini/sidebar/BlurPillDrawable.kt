package com.cantuccini.sidebar

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import java.util.Random

/**
 * Renders the Blur-my-Shell inspired pill surface:
 * translucent tinted fill + fine repeating monochrome grain noise + subtle glass border.
 */
class BlurPillDrawable(
    private val cornerRadiusPx: Float,
    private val fillArgb: Int,
    private val noiseOpacityPercent: Int,
    private val isLightSurface: Boolean,
    private val density: Float
) : Drawable() {

    private val rect = RectF()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillArgb
    }

    private val noisePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = BitmapShader(getNoiseTile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        alpha = ((noiseOpacityPercent.coerceIn(0, 25) * 255) / 100).coerceIn(0, 255)
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = if (isLightSurface) {
            Color.argb(58, 0, 0, 0)
        } else {
            Color.argb(66, 255, 255, 255)
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, fillPaint)
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(bounds, cornerRadiusPx)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        @Volatile
        private var cachedNoiseBitmap: Bitmap? = null

        fun getNoiseTile(): Bitmap {
            cachedNoiseBitmap?.let { return it }
            synchronized(this) {
                cachedNoiseBitmap?.let { return it }
                val size = 128
                val pixels = IntArray(size * size)
                val rng = Random(0xC4A7CC1L) // deterministic fine film grain
                for (i in pixels.indices) {
                    // High-contrast monochrome grain so subtle opacity reads cleanly over live blur
                    val v = if (rng.nextBoolean()) 235 + rng.nextInt(21) else rng.nextInt(32)
                    pixels[i] = Color.argb(255, v, v, v)
                }
                val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
                cachedNoiseBitmap = bmp
                return bmp
            }
        }
    }
}

/**
 * Draws the subtle 1dp glassmorphic border on the View's foreground layer so it
 * remains crisp above Samsung One UI's SemBlurInfo window blur surface.
 */
class PillBorderDrawable(
    private val cornerRadiusPx: Float,
    isLightSurface: Boolean,
    density: Float
) : Drawable() {

    private val rect = RectF()
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = if (isLightSurface) {
            Color.argb(64, 0, 0, 0)
        } else {
            Color.argb(76, 255, 255, 255)
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val inset = borderPaint.strokeWidth / 2f
        rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, borderPaint)
    }

    override fun setAlpha(alpha: Int) {
        borderPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        borderPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
