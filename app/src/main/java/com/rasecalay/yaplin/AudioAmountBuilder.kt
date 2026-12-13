package com.rasecalay.yaplin

import android.content.Context

object AudioAmountBuilder {

    private const val PREFS_VOICE = "yaplin_voice_prefs"
    private const val KEY_SPEECH_SPEED = "speech_speed" // "normal" o "fast"

    fun setSpeechSpeed(context: Context, speed: String) {
        val clean = if (speed == "fast") "fast" else "normal"
        context.getSharedPreferences(PREFS_VOICE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SPEECH_SPEED, clean)
            .apply()
    }

    fun getSpeechSpeed(context: Context): String {
        return context.getSharedPreferences(PREFS_VOICE, Context.MODE_PRIVATE)
            .getString(KEY_SPEECH_SPEED, "normal") ?: "normal"
    }
}
