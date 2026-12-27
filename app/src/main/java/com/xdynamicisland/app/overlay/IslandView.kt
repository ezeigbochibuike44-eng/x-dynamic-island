package com.xdynamicisland.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.sin

/** Sound wave that moves only when a new microphone level arrives. */
class WaveView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFFFF") }
    private var level = 0.1f
    private var phase = 0f

    fun setLevel(value: Float) {
        level = value.coerceIn(0.1f, 1f)
        phase += 0.6f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val step = width / 24f
        for (i in 0 until 24) {
            val h = height * level * (0.3f + 0.7f * abs(sin(phase + i * 0.5f)))
            val x = i * step + step * 0.25f
            canvas.drawRoundRect(x, (height - h) / 2, x + step * 0.5f, (height + h) / 2, step, step, paint)
        }
    }
}

/** The glass pill. Compact shows one line; expanded shows text, wave and buttons. */
class IslandView(context: Context) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val title = text(14f, "#F2F2F7")
    private val body = text(13f, "#C7C7D1")
    val wave = WaveView(context)
    private val buttons = LinearLayout(context).apply { gravity = Gravity.CENTER }
    private val glass = NotchDrawable(d)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        background = glass
        isClickable = true
        title.maxLines = 1
        body.maxLines = 4
        addView(title)
        addView(body)
        addView(wave, LayoutParams(LayoutParams.MATCH_PARENT, (28 * d).toInt()))
        addView(buttons)
    }

    private fun shape(radius: Float, attached: Boolean, accent: Int) {
        glass.radius = radius
        glass.attached = attached
        glass.accent = accent
        glass.refresh()
    }

    fun compact(label: String, radiusDp: Int, attached: Boolean, accent: Int) {
        shape(radiusDp * d, attached, accent)
        val side = ((if (attached) 18 else 8) * d).toInt()
        // Keep the text below the waterdrop notch.
        setPadding(side, if (attached) (26 * d).toInt() else 0, side, 0)
        title.text = label
        title.textSize = 12f
        body.visibility = GONE
        wave.visibility = GONE
        buttons.visibility = GONE
    }

    fun expanded(
        heading: String, text: String, listening: Boolean,
        actions: List<Pair<String, () -> Unit>>, attached: Boolean, accent: Int
    ) {
        shape(28 * d, attached, accent)
        val side = ((if (attached) 24 else 14) * d).toInt()
        setPadding(side, ((if (attached) 32 else 14) * d).toInt(), side, (14 * d).toInt())
        title.text = heading
        title.textSize = 15f
        body.text = text
        body.visibility = if (text.isEmpty()) GONE else VISIBLE
        wave.visibility = if (listening) VISIBLE else GONE
        buttons.removeAllViews()
        buttons.visibility = if (actions.isEmpty()) GONE else VISIBLE
        actions.forEach { (name, run) ->
            val b = text(13f, "#FFFFFF")
            b.text = name
            b.setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
            b.setOnClickListener { run() }
            buttons.addView(b)
        }
    }

    private fun text(size: Float, color: String) = TextView(context).apply {
        textSize = size
        setTextColor(Color.parseColor(color))
        gravity = Gravity.CENTER
        ellipsize = TextUtils.TruncateAt.END
    }
}
