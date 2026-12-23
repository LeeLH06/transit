package my.transit.kltracker.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import kotlin.math.max

/**
 * Draws crisp cached marker icons for live vehicles (solid pills), scheduled rail estimates
 * (dashed outlined pills), and transit stops.
 */
object MapMarkerFactory {

    private val cache = LruCache<String, Bitmap>(250)

    fun vehicleDrawable(
        context: Context,
        label: String,
        colorHex: Long,
        isScheduled: Boolean,
        isSelected: Boolean
    ): BitmapDrawable {
        val density = context.resources.displayMetrics.density
        val shortText = label.trim().take(6).ifBlank { "•" }
        val key = "v|$shortText|$colorHex|$isScheduled|$isSelected|$density"
        val existing = cache.get(key)
        if (existing != null) {
            return BitmapDrawable(context.resources, existing)
        }

        val textSize = (if (isSelected) 12f else 10.5f) * density
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val textWidth = textPaint.measureText(shortText)
        val padH = 7f * density
        val pillWidth = max(24f * density, textWidth + padH * 2f)
        val pillHeight = (if (isSelected) 24f else 20f) * density
        val margin = 4f * density

        val bmpW = (pillWidth + margin * 2f).toInt().coerceAtLeast(1)
        val bmpH = (pillHeight + margin * 2f).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val rect = RectF(margin, margin, margin + pillWidth, margin + pillHeight)
        val radius = pillHeight / 2f
        val baseColor = colorHex.toInt()
        val isLight = ColorUtils.calculateLuminance(baseColor) > 0.55

        // Soft drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33000000
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(rect.left, rect.top + 1.5f * density, rect.right, rect.bottom + 1.5f * density),
            radius,
            radius,
            shadowPaint
        )

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isScheduled) 0xF5FFFFFF.toInt() else baseColor
        }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (if (isSelected) 2.8f else if (isScheduled) 2.2f else 1.6f) * density
            color = if (isScheduled) baseColor else 0xFFFFFFFF.toInt()
            if (isScheduled) {
                pathEffect = DashPathEffect(floatArrayOf(4f * density, 2.5f * density), 0f)
            }
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        textPaint.color = when {
            isScheduled -> baseColor
            isLight -> 0xFF0F172A.toInt()
            else -> 0xFFFFFFFF.toInt()
        }
        val textBaseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(shortText, rect.centerX(), textBaseline, textPaint)

        cache.put(key, bmp)
        return BitmapDrawable(context.resources, bmp)
    }

    fun stopDrawable(
        context: Context,
        colorHex: Long,
        isRail: Boolean
    ): BitmapDrawable {
        val density = context.resources.displayMetrics.density
        val key = "s|$colorHex|$isRail|$density"
        val existing = cache.get(key)
        if (existing != null) {
            return BitmapDrawable(context.resources, existing)
        }

        val r = (if (isRail) 6f else 4.5f) * density
        val size = ((r + 3f * density) * 2f).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorHex.toInt()
            style = Paint.Style.STROKE
            strokeWidth = (if (isRail) 2.6f else 1.8f) * density
        }
        canvas.drawCircle(cx, cy, r, fill)
        canvas.drawCircle(cx, cy, r, stroke)

        cache.put(key, bmp)
        return BitmapDrawable(context.resources, bmp)
    }
}
