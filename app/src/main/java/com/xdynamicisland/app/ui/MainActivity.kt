package com.xdynamicisland.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.xdynamicisland.app.R
import com.xdynamicisland.app.features.Brain
import com.xdynamicisland.app.features.Commands
import com.xdynamicisland.app.features.Prefs
import com.xdynamicisland.app.features.TimerControl
import com.xdynamicisland.app.features.Voice
import com.xdynamicisland.app.overlay.IslandService
import kotlin.concurrent.thread

/** Chat home screen: type or speak to JARVIS. */
class MainActivity : AppCompatActivity(), TimerControl {
    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var empty: View
    private lateinit var brain: Brain
    private lateinit var commands: Commands
    private lateinit var voice: Voice
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        messages = findViewById(R.id.messages)
        scroll = findViewById(R.id.scroll)
        input = findViewById(R.id.input)
        empty = findViewById(R.id.empty)
        brain = Brain(Prefs(this))
        commands = Commands(this, this)
        voice = Voice(this)

        findViewById<View>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.send).setOnClickListener { submit(input.text.toString(), false) }
        findViewById<View>(R.id.mic).setOnClickListener { talk() }
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEND) submit(input.text.toString(), false)
            action == EditorInfo.IME_ACTION_SEND
        }
    }

    override fun onDestroy() {
        voice.shutdown()
        super.onDestroy()
    }

    private fun talk() {
        if (busy) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        input.hint = getString(R.string.listening)
        voice.listen(
            onLevel = {},
            onText = {
                input.hint = getString(R.string.input_hint)
                submit(it, true)
            },
            onError = {
                input.hint = getString(R.string.input_hint)
                bubble(it, false)
            }
        )
    }

    private fun submit(raw: String, spoken: Boolean) {
        val text = raw.trim()
        if (text.isEmpty() || busy) return
        input.setText("")
        bubble(text, true)
        val local = try {
            commands.run(text)
        } catch (e: Exception) {
            "I could not do that, sir."
        }
        if (local != null) {
            bubble(local, false)
            if (spoken) voice.speak(local)
            return
        }
        busy = true
        val pending = bubble("…", false)
        thread {
            val answer = brain.ask(text)
            runOnUiThread {
                busy = false
                if (isDestroyed) return@runOnUiThread
                pending.text = answer
                if (spoken) voice.speak(answer)
                toBottom()
            }
        }
    }

    private fun bubble(text: String, mine: Boolean): TextView {
        empty.visibility = View.GONE
        val d = resources.displayMetrics.density
        val view = TextView(this)
        view.text = text
        view.textSize = 16f
        view.setTextColor(getColor(R.color.xdi_text))
        view.setTextIsSelectable(true)
        view.setLineSpacing(4 * d, 1f)
        if (mine) {
            view.setBackgroundResource(R.drawable.bg_user)
            view.setPadding((16 * d).toInt(), (10 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
            view.maxWidth = (resources.displayMetrics.widthPixels * 0.8f).toInt()
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = if (mine) Gravity.END else Gravity.START
        params.topMargin = (18 * d).toInt()
        messages.addView(view, params)
        toBottom()
        return view
    }

    private fun toBottom() {
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    override fun startTimer(seconds: Long) {
        IslandService.instance?.startTimer(seconds)
    }

    override fun startStopwatch() {
        IslandService.instance?.startStopwatch()
    }

    override fun stopClock() {
        IslandService.instance?.stopClock()
    }
}
