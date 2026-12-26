package com.xdynamicisland.app.features

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.view.KeyEvent
import com.xdynamicisland.app.overlay.IslandService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the island must do with timers, which it owns. */
interface TimerControl {
    fun startTimer(seconds: Long)
    fun startStopwatch()
    fun stopClock()
}

/** Handles phone commands on-device. Returns null when the sentence is not a command. */
class Commands(private val context: Context, private val timers: TimerControl) {
    private companion object {
        const val NEED_ISLAND = "Turn the island on in Settings to use timers."
    }

    fun run(raw: String): String? {
        val text = raw.lowercase(Locale.UK).trim()
            .removePrefix("hey jarvis").removePrefix("jarvis").trim()
            .removePrefix("can you ").removePrefix("could you ").removePrefix("please ").trim()
            .removeSuffix(" please")
        Offline.smallTalk(text)?.let { return it }
        Offline.sum(text)?.let { return it }
        return when {
            Regex("\\b(stop|cancel)\\b.*\\b(timer|stopwatch)\\b").containsMatchIn(text) -> {
                timers.stopClock()
                if (IslandService.instance == null) NEED_ISLAND else "Stopped."
            }
            Regex("^(start )?(a |the )?stopwatch$|\\bstart\\b.*\\bstopwatch\\b").containsMatchIn(text) -> {
                timers.startStopwatch()
                if (IslandService.instance == null) NEED_ISLAND else "Stopwatch started."
            }
            Regex("\\b(set|start)\\b.*\\btimer\\b").containsMatchIn(text) -> timer(text)
            Regex("\\b(set|wake)\\b.*\\b(alarm|me)\\b").containsMatchIn(text) -> alarm(text)
            Regex("\\b(torch|flashlight)\\b.*\\b(on|off)\\b|\\b(on|off)\\b.*\\b(torch|flashlight)\\b").containsMatchIn(text) -> torch(!Regex("\\boff\\b").containsMatchIn(text))
            text.startsWith("open ") -> open(text.removePrefix("open ").trim())
            text.startsWith("launch ") -> open(text.removePrefix("launch ").trim())
            text.startsWith("call ") -> call(text.removePrefix("call ").trim())
            text == "pause" || text == "pause music" -> media(KeyEvent.KEYCODE_MEDIA_PAUSE, "Paused.")
            text == "play" || text == "play music" || text == "resume" -> media(KeyEvent.KEYCODE_MEDIA_PLAY, "Playing.")
            text == "next" || text == "next song" -> media(KeyEvent.KEYCODE_MEDIA_NEXT, "Next track.")
            text == "previous" || text == "previous song" -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track.")
            text.contains("volume up") -> volume(AudioManager.ADJUST_RAISE)
            text.contains("volume down") -> volume(AudioManager.ADJUST_LOWER)
            text == "what time is it" || text == "what's the time" -> "It is " + format("h:mm a") + "."
            text == "what's the date" || text == "what is today's date" -> "Today is " + format("EEEE, d MMMM") + "."
            text.contains("battery level") || text.contains("my battery") || text == "battery" -> "Battery is at ${battery()} percent."
            text.startsWith("search ") -> search(text.removePrefix("search ").removePrefix("for ").trim())
            else -> null
        }
    }

    fun battery(): Int =
        (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    private fun format(pattern: String) = SimpleDateFormat(pattern, Locale.UK).format(Date())

    private fun timer(text: String): String {
        var seconds = 0L
        Regex("(\\d+)\\s*(hour|minute|second)").findAll(text).forEach {
            val n = it.groupValues[1].toLongOrNull() ?: 0L
            seconds += n * when (it.groupValues[2]) {
                "hour" -> 3600L
                "minute" -> 60L
                else -> 1L
            }
        }
        if (seconds <= 0L || seconds > 86400L) return "Say, for example, set a timer for 5 minutes."
        if (IslandService.instance == null) return NEED_ISLAND
        timers.startTimer(seconds)
        return "Timer set."
    }

    private fun alarm(text: String): String {
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)?").find(text)
            ?: return "Say, for example, set an alarm for 7 AM."
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].toIntOrNull() ?: 0
        val half = m.groupValues[3]
        if (half.startsWith("p") && hour < 12) hour += 12
        if (half.startsWith("a") && hour == 12) hour = 0
        if (hour > 23 || minute > 59) return "That is not a valid time."
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return if (start(intent)) String.format(Locale.UK, "Alarm set for %02d:%02d.", hour, minute)
        else "I could not set the alarm."
    }

    private fun torch(on: Boolean): String = try {
        val cameras = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cameras.cameraIdList.first {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        cameras.setTorchMode(id, on)
        if (on) "Torch on." else "Torch off."
    } catch (e: Exception) {
        "The torch is not available."
    }

    private fun open(name: String): String {
        val pm = context.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        fun label(i: Int) = apps[i].loadLabel(pm).toString().lowercase(Locale.UK)
        val wanted = name.replace(" ", "").replace("'", "")
        fun plain(i: Int) = label(i).replace(" ", "")
        val index = apps.indices.firstOrNull { plain(it) == wanted }
            ?: apps.indices.firstOrNull { wanted.length >= 3 && plain(it).contains(wanted) }
            ?: return "I could not find $name."
        val intent = pm.getLaunchIntentForPackage(apps[index].activityInfo.packageName)
        return if (intent != null && start(intent)) "Opening $name." else "I could not open $name."
    }

    private fun call(name: String): String {
        var number = name.filter { it.isDigit() || it == '+' }
        if (number.length < 5) {
            if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                return "Allow contacts in the app first."
            }
            val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(name))
            val columns = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
            number = context.contentResolver.query(uri, columns, null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: return "I could not find $name in your contacts."
        }
        val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
        return if (start(dial)) "Tap call to ring $name." else "I could not open the dialler."
    }

    private fun search(query: String): String {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))
        return if (start(intent)) "Searching." else "No browser found."
    }

    fun media(key: Int, reply: String): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        return reply
    }

    private fun volume(direction: Int): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return "Done."
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }
}
