package com.xdynamicisland.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.xdynamicisland.app.R
import com.xdynamicisland.app.XApp
import com.xdynamicisland.app.data.IslandSettings
import com.xdynamicisland.app.features.Prefs
import com.xdynamicisland.app.overlay.IslandService

/** One scrolling screen: permissions, on/off, calibration and settings. */
class MainActivity : AppCompatActivity() {
    private val repo get() = (application as XApp).settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val root = findViewById<LinearLayout>(R.id.container)
        val prefs = Prefs(this)

        heading(root, "1. Permissions")
        button(root, "Allow display over apps") {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        button(root, "Allow microphone and contacts") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS), 1)
        }
        button(root, "Allow notification access (optional)") {
            open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        button(root, "Set JARVIS as assist app (long-press Home)") {
            open(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
        }

        heading(root, "2. Island")
        button(root, "Turn island on") {
            if (Settings.canDrawOverlays(this)) {
                repo.save(repo.load().copy(enabled = true))
                IslandService.send(this)
            } else {
                toast("Allow display over apps first")
            }
        }
        button(root, "Turn island off") {
            repo.save(repo.load().copy(enabled = false))
            stopService(Intent(this, IslandService::class.java))
        }

        heading(root, "3. Calibrate")
        slider(root, "Width", IslandSettings.MIN_WIDTH_DP, IslandSettings.MAX_WIDTH_DP, repo.load().widthDp) { s, v -> s.copy(widthDp = v) }
        slider(root, "Height", IslandSettings.MIN_HEIGHT_DP, IslandSettings.MAX_HEIGHT_DP, repo.load().heightDp) { s, v -> s.copy(heightDp = v) }
        slider(root, "From top", IslandSettings.MIN_TOP_OFFSET_DP, IslandSettings.MAX_TOP_OFFSET_DP, repo.load().topOffsetDp) { s, v -> s.copy(topOffsetDp = v) }
        slider(root, "Left or right", -IslandSettings.MAX_HORIZONTAL_OFFSET_DP, IslandSettings.MAX_HORIZONTAL_OFFSET_DP, repo.load().horizontalOffsetDp) { s, v -> s.copy(horizontalOffsetDp = v) }
        slider(root, "Roundness", IslandSettings.MIN_CORNER_RADIUS_DP, IslandSettings.MAX_CORNER_RADIUS_DP, repo.load().cornerRadiusDp) { s, v -> s.copy(cornerRadiusDp = v) }

        heading(root, "4. Settings")
        check(root, "Show notifications and calls", prefs.notifications) { prefs.notifications = it }
        check(root, "Vibrate", prefs.haptics) { prefs.haptics = it }

        heading(root, "5. AI chat (optional)")
        val key = field(root, "API key", prefs.apiKey, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val url = field(root, "API address", prefs.apiUrl, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val model = field(root, "Model", prefs.model, InputType.TYPE_CLASS_TEXT)
        button(root, "Save AI settings") {
            prefs.apiKey = key.text.toString()
            prefs.apiUrl = url.text.toString()
            prefs.model = model.text.toString()
            toast("Saved")
        }

        TextView(this).also {
            it.text = "Long-press the island to talk. Tap it for music and battery.\nBuilt by Chibuike."
            it.setPadding(0, 40, 0, 0)
            root.addView(it)
        }
    }

    private fun heading(root: LinearLayout, text: String) {
        val v = TextView(this)
        v.text = text
        v.textSize = 18f
        v.setPadding(0, 40, 0, 12)
        root.addView(v)
    }

    private fun button(root: LinearLayout, text: String, onClick: () -> Unit) {
        val v = Button(this)
        v.text = text
        v.setOnClickListener { onClick() }
        root.addView(v)
    }

    private fun check(root: LinearLayout, text: String, value: Boolean, onChange: (Boolean) -> Unit) {
        val v = CheckBox(this)
        v.text = text
        v.isChecked = value
        v.setOnCheckedChangeListener { _, on -> onChange(on) }
        root.addView(v)
    }

    private fun field(root: LinearLayout, hint: String, value: String, type: Int): EditText {
        val v = EditText(this)
        v.hint = hint
        v.inputType = type
        v.setText(value)
        root.addView(v)
        return v
    }

    private fun slider(
        root: LinearLayout,
        name: String,
        min: Int,
        max: Int,
        value: Int,
        change: (IslandSettings, Int) -> IslandSettings
    ) {
        val label = TextView(this)
        label.text = "$name: $value"
        val bar = SeekBar(this)
        bar.max = max - min
        bar.progress = value - min
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val v = progress + min
                label.text = "$name: $v"
                repo.save(change(repo.load(), v))
                if (IslandService.instance != null) IslandService.send(this@MainActivity, IslandService.ACTION_REFRESH)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        root.addView(label)
        root.addView(bar)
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
