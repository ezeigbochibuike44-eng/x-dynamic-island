package com.xdynamicisland.app.features

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.xdynamicisland.app.overlay.IslandService
import java.util.Locale
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.SpeechService

/** Speech in and speech out. Use from the main thread only. */
class Voice(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private var session = 0
    private var offline: SpeechService? = null
    private var offlineRecognizer: Recognizer? = null
    private var ready = false
    private val main = Handler(Looper.getMainLooper())
    private val resumeWake = Runnable { IslandService.instance?.setVoiceBusy(false) }
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.language = Locale.UK
                ready = true
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) = resumeSoon()

                    @Deprecated("Required by the platform")
                    override fun onError(id: String?) = resumeSoon()
                })
            }
        }
    }

    fun listen(onLevel: (Float) -> Unit, onText: (String) -> Unit, onError: (String) -> Unit) {
        cancel()
        tts.stop()
        main.removeCallbacks(resumeWake)
        IslandService.instance?.setVoiceBusy(true)
        val id = session
        if (!online() || !SpeechRecognizer.isRecognitionAvailable(context)) {
            main.postDelayed({ if (id == session) listenOffline(id, onText, onError) }, 250)
            return
        }
        // Give the wake word a moment to let go of the microphone.
        main.postDelayed({ if (id == session) start(id, true, onLevel, onText, onError) }, 350)
    }

    private fun start(
        id: Int,
        mayRetry: Boolean,
        onLevel: (Float) -> Unit,
        onText: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        recognizer?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        var partial = ""
        fun first(bundle: Bundle?) =
            bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

        fun done(text: String, problem: String) {
            session++
            resumeSoon()
            if (text.isBlank()) onError(problem) else onText(text)
        }

        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                if (id == session) done(first(results).ifBlank { partial }, "I heard nothing. Speak after the island opens.")
            }

            override fun onPartialResults(partialResults: Bundle?) {
                first(partialResults).let { if (it.isNotBlank()) partial = it }
            }

            override fun onError(error: Int) {
                if (id != session) return
                if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_SERVER
                ) {
                    r.destroy()
                    listenOffline(id, onText, onError)
                    return
                }
                val retry = error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    error == SpeechRecognizer.ERROR_CLIENT
                if (partial.isBlank() && retry && mayRetry) {
                    main.postDelayed({ if (id == session) start(id, false, onLevel, onText, onError) }, 400)
                    return
                }
                done(partial, reason(error))
            }

            override fun onRmsChanged(rmsdB: Float) = onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        )
    }

    private fun online(): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.getNetworkCapabilities(manager.activeNetwork)
        return network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    /** Recognition on the phone itself, used with no internet. */
    private fun listenOffline(id: Int, onText: (String) -> Unit, onError: (String) -> Unit) {
        SpeechModel.get(context) { model ->
            if (id != session) return@get
            if (model == null) {
                resumeSoon()
                onError("The offline speech model could not load.")
                return@get
            }
            fun done(hypothesis: String?) {
                if (id != session) return
                val heard = JSONObject(hypothesis ?: "{}").optString("text").replace("[unk]", "").trim()
                session++
                stopOffline()
                resumeSoon()
                if (heard.isEmpty()) onError("I heard nothing. Try again.") else onText(Offline.digits(heard))
            }
            try {
                val r = Recognizer(model, 16000f)
                offlineRecognizer = r
                val service = SpeechService(r, 16000f)
                offline = service
                service.startListening(object : org.vosk.android.RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) {}
                    override fun onResult(hypothesis: String?) {
                        if (JSONObject(hypothesis ?: "{}").optString("text").isNotBlank()) done(hypothesis)
                    }
                    override fun onFinalResult(hypothesis: String?) = done(hypothesis)
                    override fun onError(exception: Exception?) = done(null)
                    override fun onTimeout() = done(offlineRecognizer?.finalResult)
                }, 8000)
            } catch (e: Exception) {
                stopOffline()
                resumeSoon()
                onError("The microphone is busy. Try again.")
            }
        }
    }

    private fun stopOffline() {
        offline?.let {
            it.stop()
            it.shutdown()
        }
        offline = null
        offlineRecognizer?.close()
        offlineRecognizer = null
    }

    private fun reason(error: Int) = when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            "Microphone blocked. Allow it for this app and the Google app."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech needs a better internet connection."
        SpeechRecognizer.ERROR_AUDIO -> "The microphone is busy (error 3)."
        SpeechRecognizer.ERROR_SERVER -> "Google speech server error (4)."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I heard no speech (error 6)."
        SpeechRecognizer.ERROR_NO_MATCH -> "I could not make out the words (error 7)."
        else -> "Speech failed (error $error)."
    }

    fun speak(text: String) {
        if (!ready) return
        main.removeCallbacks(resumeWake)
        IslandService.instance?.setVoiceBusy(true)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "xdi")
    }

    fun cancel() {
        session++
        recognizer?.destroy()
        recognizer = null
        stopOffline()
        resumeSoon()
    }

    /** The wake word takes the microphone back shortly after we stop talking or listening. */
    private fun resumeSoon() {
        main.removeCallbacks(resumeWake)
        main.postDelayed(resumeWake, 700)
    }

    fun shutdown() {
        cancel()
        tts.shutdown()
    }
}
