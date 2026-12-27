package com.xdynamicisland.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import com.xdynamicisland.app.R
import com.xdynamicisland.app.XApp
import com.xdynamicisland.app.features.Brain
import com.xdynamicisland.app.features.Commands
import com.xdynamicisland.app.features.NotificationBridge
import com.xdynamicisland.app.features.Prefs
import com.xdynamicisland.app.features.TimerControl
import com.xdynamicisland.app.features.Voice
import com.xdynamicisland.app.features.WakeWord
import com.xdynamicisland.app.ui.MainActivity
import java.util.Locale
import kotlin.concurrent.thread

/** Owns the island window. Everything is event driven; it only ticks while a clock runs. */
class IslandService : Service(), TimerControl {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var windows: WindowManager
    private lateinit var view: IslandView
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var voice: Voice
    private lateinit var wake: WakeWord
    private lateinit var commands: Commands
    private lateinit var brain: Brain
    private lateinit var prefs: Prefs
    private var attached = false
    private var isExpanded = false
    private var timerEnd = 0L
    private var stopwatchStart = 0L
    private var request = 0

    private val collapse = Runnable { showCompact() }
    private val tick = object : Runnable {
        override fun run() {
            if (timerEnd > 0 && SystemClock.elapsedRealtime() >= timerEnd) {
                timerEnd = 0
                buzz(600)
                voice.speak("Your timer is done, sir.")
                showMessage("Timer done", "", emptyList(), 10000, AMBER)
            }
            if (!isExpanded) showCompact()
            if (timerEnd > 0 || stopwatchStart > 0) handler.postDelayed(this, 1000)
        }
    }

    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> wake.screenOff = true
                Intent.ACTION_SCREEN_ON -> wake.screenOff = false
                Intent.ACTION_POWER_CONNECTED -> showMessage("Charging", "${commands.battery()}%", emptyList(), 3000, GREEN)
                Intent.ACTION_POWER_DISCONNECTED -> showMessage("Unplugged", "${commands.battery()}%", emptyList(), 3000)
                Intent.ACTION_HEADSET_PLUG -> if (!isInitialStickyBroadcast) {
                    val on = intent.getIntExtra("state", 0) == 1
                    showMessage(if (on) "Headphones connected" else "Headphones removed", "", emptyList(), 2500)
                }
            }
        }
    }

    private var offline = false
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) {
            handler.post {
                if (offline) showMessage("Back online", "", emptyList(), 2500)
                offline = false
            }
        }

        override fun onLost(n: Network) {
            handler.post {
                offline = true
                showMessage("Offline", "", emptyList(), 2500)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, notification())
        windows = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        voice = Voice(this)
        wake = WakeWord(this) { listen() }
        commands = Commands(this, this)
        brain = Brain(prefs)
        view = IslandView(this)
        view.setOnClickListener { if (isExpanded) showCompact() else showPanel() }
        view.setOnLongClickListener {
            listen()
            true
        }
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(events, filter)
        (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).registerDefaultNetworkCallback(network)
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            val repo = (application as XApp).settings
            repo.save(repo.load().copy(enabled = false))
            stopSelf()
            return START_NOT_STICKY
        }
        if (!attached) {
            windows.addView(view, params)
            attached = true
            showCompact()
        }
        wake.enabled = prefs.wakeWord
        when (intent?.action) {
            ACTION_LISTEN -> listen()
            ACTION_REFRESH -> showCompact()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(events)
        (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(network)
        voice.shutdown()
        wake.release()
        if (attached) windows.removeView(view)
        attached = false
        super.onDestroy()
    }

    fun setVoiceBusy(busy: Boolean) {
        wake.voiceBusy = busy
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun place(width: Int, height: Int) {
        val s = (application as XApp).settings.load()
        params.width = width
        params.height = height
        params.x = dp(s.horizontalOffsetDp)
        params.y = dp(s.topOffsetDp)
        if (attached) windows.updateViewLayout(view, params)
    }

    private fun showCompact() {
        handler.removeCallbacks(collapse)
        isExpanded = false
        val s = (application as XApp).settings.load()
        val label = clock()
        view.compact(label, s.cornerRadiusDp, s.topOffsetDp == 0, if (label.isEmpty()) IDLE else AMBER)
        place(dp(s.widthDp), dp(s.heightDp))
    }

    private fun clock(): String {
        val now = SystemClock.elapsedRealtime()
        val seconds = when {
            timerEnd > 0 -> (timerEnd - now + 999) / 1000
            stopwatchStart > 0 -> (now - stopwatchStart) / 1000
            else -> return ""
        }.coerceAtLeast(0)
        return String.format(Locale.UK, "%02d:%02d", seconds / 60, seconds % 60)
    }

    private fun expand(
        title: String, body: String, listening: Boolean,
        actions: List<Pair<String, () -> Unit>>, accent: Int = BLUE
    ) {
        handler.removeCallbacks(collapse)
        val attached = (application as XApp).settings.load().topOffsetDp == 0
        view.expanded(title, body, listening, actions, attached, accent)
        place(resources.displayMetrics.widthPixels - dp(24), WindowManager.LayoutParams.WRAP_CONTENT)
        if (!isExpanded) {
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(180).start()
        }
        isExpanded = true
    }

    fun showMessage(
        title: String, body: String, actions: List<Pair<String, () -> Unit>>, millis: Long, accent: Int = BLUE
    ) {
        expand(title, body, false, actions, accent)
        handler.postDelayed(collapse, millis)
    }

    private fun showPanel() {
        val track = NotificationBridge.nowPlaying(this)
        val running = if (clock().isEmpty()) "" else "\n" + clock()
        val actions = mutableListOf<Pair<String, () -> Unit>>(
            "Talk" to { listen() },
            "⏮" to { commands.media(KeyEvent.KEYCODE_MEDIA_PREVIOUS, ""); Unit },
            "⏯" to { commands.media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, ""); Unit },
            "⏭" to { commands.media(KeyEvent.KEYCODE_MEDIA_NEXT, ""); Unit }
        )
        if (running.isNotEmpty()) actions.add("Stop" to { stopClock(); showCompact() })
        showMessage(track ?: "JARVIS", "Battery ${commands.battery()}%$running", actions, 8000)
    }

    private fun listen() {
        buzz(40)
        val id = ++request
        expand("Listening…", "", true, listOf("Cancel" to { request++; voice.cancel(); showCompact() }), PURPLE)
        voice.listen(
            onLevel = { view.wave.setLevel(it) },
            onText = { answer(id, it) },
            onError = { showMessage("JARVIS", it, listOf("Retry" to { listen() }), 5000) }
        )
    }

    private fun answer(id: Int, question: String) {
        val local = try {
            commands.run(question)
        } catch (e: Exception) {
            "I could not do that, sir."
        }
        if (local != null) {
            reply(local)
            return
        }
        expand(question, "Thinking…", false, emptyList(), PURPLE)
        thread {
            val text = brain.ask(question)
            handler.post { if (id == request && instance === this) reply(text) }
        }
    }

    private fun reply(text: String) {
        voice.speak(text)
        val actions = listOf<Pair<String, () -> Unit>>("Talk" to { listen() }, "Close" to { showCompact() })
        showMessage("JARVIS", text, actions, (4000L + text.length * 60L).coerceAtMost(20000L), PURPLE)
    }

    override fun startTimer(seconds: Long) {
        stopwatchStart = 0
        timerEnd = SystemClock.elapsedRealtime() + seconds * 1000
        restartTick()
    }

    override fun startStopwatch() {
        timerEnd = 0
        stopwatchStart = SystemClock.elapsedRealtime()
        restartTick()
    }

    override fun stopClock() {
        timerEnd = 0
        stopwatchStart = 0
        handler.removeCallbacks(tick)
    }

    private fun restartTick() {
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 1000)
    }

    private fun buzz(millis: Long) {
        if (!prefs.haptics) return
        (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            .vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun notification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel("island", "Island", NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "island")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("X Dynamic Island is on")
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val IDLE = 0x33FFFFFF
        private const val BLUE = 0xFF6FA8DC.toInt()
        private const val GREEN = 0xFF40E0A0.toInt()
        private const val AMBER = 0xFFFFB020.toInt()
        private const val PURPLE = 0xFF9B7BFF.toInt()
        const val ACTION_LISTEN = "com.xdynamicisland.app.LISTEN"
        const val ACTION_REFRESH = "com.xdynamicisland.app.REFRESH"
        const val ACTION_STOP = "com.xdynamicisland.app.STOP"

        @Volatile
        var instance: IslandService? = null
            private set

        fun send(context: Context, action: String? = null) {
            context.startForegroundService(Intent(context, IslandService::class.java).setAction(action))
        }
    }
}
