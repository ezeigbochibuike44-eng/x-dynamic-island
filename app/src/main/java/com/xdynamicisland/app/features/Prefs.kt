package com.xdynamicisland.app.features

import android.content.Context

/** Assistant and feature switches, kept privately on the phone. */
class Prefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("xdi_features", Context.MODE_PRIVATE)

    var apiKey: String
        get() = p.getString("api_key", "") ?: ""
        set(v) = p.edit().putString("api_key", v.trim()).apply()
    var apiUrl: String
        get() = p.getString("api_url", DEFAULT_URL) ?: DEFAULT_URL
        set(v) = p.edit().putString("api_url", v.trim().ifEmpty { DEFAULT_URL }).apply()
    var model: String
        get() = p.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(v) = p.edit().putString("model", v.trim().ifEmpty { DEFAULT_MODEL }).apply()
    var notifications: Boolean
        get() = p.getBoolean("notifications", true)
        set(v) = p.edit().putBoolean("notifications", v).apply()
    var wakeWord: Boolean
        get() = p.getBoolean("wake_word", true)
        set(v) = p.edit().putBoolean("wake_word", v).apply()
    var haptics: Boolean
        get() = p.getBoolean("haptics", true)
        set(v) = p.edit().putBoolean("haptics", v).apply()

    companion object {
        const val DEFAULT_URL = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
        const val DEFAULT_MODEL = "gemini-flash-latest"
    }
}
