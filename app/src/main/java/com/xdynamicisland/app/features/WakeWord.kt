package com.xdynamicisland.app.features

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

/** Listens on the phone, offline, for "Hey Jarvis". Audio never leaves the device. */
class WakeWord(private val context: Context, private val onWake: () -> Unit) : RecognitionListener {
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var service: SpeechService? = null
    private var loading = false
    private var released = false

    var enabled = false
        set(value) { field = value; update() }
    var voiceBusy = false
        set(value) { field = value; update() }
    var screenOff = false
        set(value) { field = value; update() }

    fun update() {
        if (released || !enabled || voiceBusy || screenOff) {
            stop()
            return
        }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val m = model
        if (m == null) {
            load()
        } else if (service == null) {
            try {
                val r = Recognizer(m, RATE, "[\"hey jarvis\", \"[unk]\"]")
                recognizer = r
                service = SpeechService(r, RATE).also { it.startListening(this) }
            } catch (e: Exception) {
                Log.e(TAG, "Wake word could not start", e)
                stop()
            }
        }
    }

    fun release() {
        released = true
        stop()
        model?.close()
        model = null
    }

    private fun load() {
        if (loading) return
        loading = true
        StorageService.unpack(context, "model-en-us", "model", { loaded ->
            loading = false
            if (released) {
                loaded.close()
            } else {
                model = loaded
                update()
            }
        }, { error ->
            loading = false
            Log.e(TAG, "Wake word model failed to load", error)
        })
    }

    private fun stop() {
        service?.let {
            it.stop()
            it.shutdown()
        }
        service = null
        recognizer?.close()
        recognizer = null
    }

    private fun check(hypothesis: String?) {
        if (service != null && hypothesis?.contains("hey jarvis") == true) {
            stop()
            onWake()
        }
    }

    override fun onPartialResult(hypothesis: String?) = check(hypothesis)
    override fun onResult(hypothesis: String?) = check(hypothesis)
    override fun onFinalResult(hypothesis: String?) {}
    override fun onError(exception: Exception?) {
        Log.e(TAG, "Wake word error", exception)
        stop()
    }
    override fun onTimeout() {}

    private companion object {
        const val RATE = 16000f
        const val TAG = "WakeWord"
    }
}
