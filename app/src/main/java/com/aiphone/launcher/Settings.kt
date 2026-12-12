package com.aiphone.launcher

import android.content.Context
import com.aiphone.launcher.brain.Brain

/**
 * Settings kept on the phone. In this prototype the API key is stored on the device;
 * before a public release it should move to your own server, so the key never ships in the app.
 */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("api_key", "").orEmpty()
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    var model: String
        get() = prefs.getString("model", Brain.DEFAULT_MODEL).orEmpty().ifBlank { Brain.DEFAULT_MODEL }
        set(value) = prefs.edit().putString("model", value.trim()).apply()

    var speakReplies: Boolean
        get() = prefs.getBoolean("speak_replies", true)
        set(value) = prefs.edit().putBoolean("speak_replies", value).apply()

    var emergencyNumber: String
        get() = prefs.getString("emergency_number", "999").orEmpty().ifBlank { "999" }
        set(value) = prefs.edit().putString("emergency_number", value.trim()).apply()
}
