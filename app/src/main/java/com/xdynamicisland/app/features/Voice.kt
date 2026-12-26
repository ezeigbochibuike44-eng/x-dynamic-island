package com.xdynamicisland.app.features

import android.content.Context
import android.content.Intent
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

/** Speech in and speech out. Use from the main thread only. */
class Voice(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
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
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            resumeSoon()
            onError("No speech service. Install or enable the Google app.")
            return
        }
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                resumeSoon()
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (text.isNullOrBlank()) onError("I did not catch that.") else onText(text)
            }

            override fun onError(error: Int) {
                resumeSoon()
                onError(
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Allow the microphone in the app."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech needs internet."
                        else -> "I did not catch that."
                    }
                )
            }

            override fun onRmsChanged(rmsdB: Float) = onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        )
    }

    fun speak(text: String) {
        if (!ready) return
        main.removeCallbacks(resumeWake)
        IslandService.instance?.setVoiceBusy(true)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "xdi")
    }

    fun cancel() {
        recognizer?.destroy()
        recognizer = null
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
