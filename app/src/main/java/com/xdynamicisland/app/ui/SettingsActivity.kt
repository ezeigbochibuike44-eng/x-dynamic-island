package com.xdynamicisland.app.ui

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.xdynamicisland.app.R
import com.xdynamicisland.app.XApp
import com.xdynamicisland.app.data.IslandSettings
import com.xdynamicisland.app.features.Prefs
import com.xdynamicisland.app.overlay.IslandService

/** "Control core": glowing header and colour-coded cards. */
class SettingsActivity : AppCompatActivity() {
    private val repo get() = (application as XApp).settings
    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        root = findViewById(R.id.container)
        prefs = Prefs(this)
        header()

        var card = card("Island", "#00E5FF")
        toggle(card, "Show the island", "Floating pill around your notch", repo.load().enabled) { on -> power(on) }
        toggle(card, "Hey Jarvis", "Offline wake word while the screen is on", prefs.wakeWord) {
            prefs.wakeWord = it
            refresh()
        }
        toggle(card, "Notifications and calls", "Needs notification access", prefs.notifications) { prefs.notifications = it }
        toggle(card, "Vibration", "Buzz when listening starts", prefs.haptics) { prefs.haptics = it }

        card = card("Access", "#B388FF")
        action(card, "Display over other apps") {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        action(card, "Microphone and contacts") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS), 1)
        }
        action(card, "Notification access") { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        action(card, "Long-press Home for JARVIS") { open(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }

        card = card("Brain", "#FFB74D")
        note(card, "Paste your AI key to ask anything. OpenRouter and Groq keys are detected.")
        val key = field(card, "API key", prefs.apiKey, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val url = field(card, "API address", prefs.apiUrl, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val model = field(card, "Model", prefs.model, InputType.TYPE_CLASS_TEXT)
        action(card, "Save brain") {
            val typed = key.text.toString().trim()
            val untouched = url.text.toString() == Prefs.DEFAULT_URL
            if (untouched && typed.startsWith("sk-or-")) {
                url.setText("https://openrouter.ai/api/v1/chat/completions")
                model.setText("openrouter/free")
            } else if (untouched && typed.startsWith("gsk_")) {
                url.setText("https://api.groq.com/openai/v1/chat/completions")
                toast("Now enter a Groq model name and save again")
            }
            prefs.apiKey = typed
            prefs.apiUrl = url.text.toString()
            prefs.model = model.text.toString()
            toast("Saved")
        }

        card = card("Fit to your notch", "#69F0AE")
        slider(card, "Width", IslandSettings.MIN_WIDTH_DP, IslandSettings.MAX_WIDTH_DP, repo.load().widthDp) { s, v -> s.copy(widthDp = v) }
        slider(card, "Height", IslandSettings.MIN_HEIGHT_DP, IslandSettings.MAX_HEIGHT_DP, repo.load().heightDp) { s, v -> s.copy(heightDp = v) }
        slider(card, "From top", IslandSettings.MIN_TOP_OFFSET_DP, IslandSettings.MAX_TOP_OFFSET_DP, repo.load().topOffsetDp) { s, v -> s.copy(topOffsetDp = v) }
        slider(card, "Left or right", -IslandSettings.MAX_HORIZONTAL_OFFSET_DP, IslandSettings.MAX_HORIZONTAL_OFFSET_DP, repo.load().horizontalOffsetDp) { s, v -> s.copy(horizontalOffsetDp = v) }
        slider(card, "Roundness", IslandSettings.MIN_CORNER_RADIUS_DP, IslandSettings.MAX_CORNER_RADIUS_DP, repo.load().cornerRadiusDp) { s, v -> s.copy(cornerRadiusDp = v) }

        label(root, "Built by Chibuike", 12f, "#777788").gravity = Gravity.CENTER
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    private fun power(on: Boolean) {
        if (!on) {
            repo.save(repo.load().copy(enabled = false))
            stopService(Intent(this, IslandService::class.java))
        } else if (Settings.canDrawOverlays(this)) {
            repo.save(repo.load().copy(enabled = true))
            IslandService.send(this)
        } else {
            toast("Allow display over other apps, then switch this on")
        }
    }

    private fun refresh() {
        if (IslandService.instance != null) IslandService.send(this, IslandService.ACTION_REFRESH)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun shape(radius: Int, vararg colors: String) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        colors.map { Color.parseColor(it) }.toIntArray()
    ).apply { cornerRadius = dp(radius).toFloat() }

    private fun header() {
        val orb = View(this)
        orb.background = shape(48, "#00E5FF", "#7C4DFF", "#FF4081")
        val size = LinearLayout.LayoutParams(dp(96), dp(96))
        size.gravity = Gravity.CENTER_HORIZONTAL
        size.topMargin = dp(16)
        root.addView(orb, size)
        label(root, "J·A·R·V·I·S", 26f, "#FFFFFF").gravity = Gravity.CENTER
        label(root, "Control core", 13f, "#8888AA").gravity = Gravity.CENTER
    }

    private fun card(title: String, accent: String): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.background = shape(24, "#1B1B2A", "#12121C").apply { setStroke(dp(1), Color.parseColor("#55" + accent.drop(1))) }
        box.setPadding(dp(18), dp(10), dp(18), dp(16))
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        params.topMargin = dp(18)
        root.addView(box, params)
        label(box, title.uppercase(), 13f, accent).letterSpacing = 0.15f
        return box
    }

    private fun label(parent: LinearLayout, text: String, size: Float, color: String): TextView {
        val v = TextView(this)
        v.text = text
        v.textSize = size
        v.setTextColor(Color.parseColor(color))
        v.setPadding(0, dp(8), 0, 0)
        parent.addView(v)
        return v
    }

    private fun note(parent: LinearLayout, text: String) {
        label(parent, text, 12f, "#9999AA")
    }

    private fun toggle(parent: LinearLayout, title: String, detail: String, value: Boolean, onChange: (Boolean) -> Unit) {
        val v = SwitchCompat(this)
        v.text = title
        v.textSize = 16f
        v.setTextColor(Color.WHITE)
        v.isChecked = value
        v.setPadding(0, dp(14), 0, 0)
        v.setOnCheckedChangeListener { _, on -> onChange(on) }
        parent.addView(v, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        note(parent, detail)
    }

    private fun action(parent: LinearLayout, text: String, onClick: () -> Unit) {
        val v = TextView(this)
        v.text = "$text   ›"
        v.textSize = 15f
        v.setTextColor(Color.WHITE)
        v.background = shape(16, "#2A2A40", "#22223A")
        v.setPadding(dp(16), dp(14), dp(16), dp(14))
        v.setOnClickListener { onClick() }
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        params.topMargin = dp(10)
        parent.addView(v, params)
    }

    private fun field(parent: LinearLayout, hint: String, value: String, type: Int): EditText {
        note(parent, hint)
        val v = EditText(this)
        v.inputType = type
        v.textSize = 14f
        v.setTextColor(Color.WHITE)
        v.setText(value)
        parent.addView(v)
        return v
    }

    private fun slider(
        parent: LinearLayout,
        name: String,
        min: Int,
        max: Int,
        value: Int,
        change: (IslandSettings, Int) -> IslandSettings
    ) {
        val text = label(parent, "$name  $value", 14f, "#DDDDEE")
        val bar = SeekBar(this)
        bar.max = max - min
        bar.progress = value - min
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val v = progress + min
                text.text = "$name  $v"
                repo.save(change(repo.load(), v))
                refresh()
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        parent.addView(bar)
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            toast("Open this in your phone settings")
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
