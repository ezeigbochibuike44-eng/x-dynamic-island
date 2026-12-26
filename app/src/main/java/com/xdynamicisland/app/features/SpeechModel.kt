package com.xdynamicisland.app.features

import android.content.Context
import android.util.Log
import org.vosk.Model
import org.vosk.android.StorageService

/** One shared offline speech model for the wake word and offline listening. Main thread only. */
object SpeechModel {
    private var model: Model? = null
    private var loading = false
    private val waiting = ArrayList<(Model?) -> Unit>()

    fun get(context: Context, ready: (Model?) -> Unit) {
        model?.let {
            ready(it)
            return
        }
        waiting.add(ready)
        if (loading) return
        loading = true
        StorageService.unpack(context.applicationContext, "model-en-us", "model", { finish(it) }, { error ->
            Log.e("SpeechModel", "Model failed to load", error)
            finish(null)
        })
    }

    private fun finish(loaded: Model?) {
        loading = false
        model = loaded
        val callbacks = waiting.toList()
        waiting.clear()
        callbacks.forEach { it(loaded) }
    }
}
