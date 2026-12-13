package com.rasecalay.yaplin

import android.content.Context

object AudioAmountBuilder {

    private const val PREFS_VOICE = "yaplin_voice_prefs"
    private const val KEY_VOICE_GENDER = "voice_gender" // "f" = Mujer, "m" = Hombre

    fun setVoiceGender(context: Context, gender: String) {
        val clean = if (gender == "m") "m" else "f"
        context.getSharedPreferences(PREFS_VOICE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VOICE_GENDER, clean)
            .apply()
    }

    fun getVoiceGender(context: Context): String {
        return context.getSharedPreferences(PREFS_VOICE, Context.MODE_PRIVATE)
            .getString(KEY_VOICE_GENDER, "f") ?: "f"
    }
}
