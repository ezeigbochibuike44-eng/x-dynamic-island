package com.xdynamicisland.app.overlay

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Island body. When [attached] it hangs from the top screen edge with curved shoulders,
 * so the waterdrop notch sits inside it. Otherwise it is a floating rounded pill.
 */
class NotchDrawable(private val density: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val body = Path()
    private val edge = Path()

    var radius = 22f * density
    var attached = true
    var accent = 0x33FFFFFF

    /** Width of each curved shoulder. */
    val shoulder = 10f * density

    fun refresh() {
        build(bounds)
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) = build(bounds)

    private fun build(b: Rect) {
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0 || h <= 0) return
        fill.shader = LinearGradient(0f, 0f, 0f, h, 0xFF000000.toInt(), 0xFF171717.toInt(), Shader.TileMode.CLAMP)
        body.reset()
        edge.reset()
        val inset = line.strokeWidth / 2
        if (attached) {
            val left = shoulder
            val right = w - shoulder
            val bottom = h - inset
            val r = minOf(radius, (right - left) / 2, bottom - shoulder).coerceAtLeast(0f)
            edge.moveTo(0f, 0f)
            edge.quadTo(left, 0f, left, shoulder)
            edge.lineTo(left, bottom - r)
            edge.quadTo(left, bottom, left + r, bottom)
            edge.lineTo(right - r, bottom)
            edge.quadTo(right, bottom, right, bottom - r)
            edge.lineTo(right, shoulder)
            edge.quadTo(right, 0f, w, 0f)
            body.addPath(edge)
            body.close()
        } else {
            val r = minOf(radius, w / 2, h / 2)
            body.addRoundRect(inset, inset, w - inset, h - inset, r, r, Path.Direction.CW)
            edge.addPath(body)
        }
    }

    override fun draw(canvas: Canvas) {
        line.color = accent
        canvas.drawPath(body, fill)
        canvas.drawPath(edge, line)
    }

    override fun setAlpha(alpha: Int) {
        fill.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
