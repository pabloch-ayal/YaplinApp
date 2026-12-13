package com.rasecalay.yaplin

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale
import kotlin.math.roundToInt

class TtsSpeaker(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false
    private var isInitializing = false
    private var pendingMessage: String? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null

    init {
        initEngine()
    }

    private fun initEngine() {
        if (isInitializing) return
        isInitializing = true
        try {
            tts?.shutdown()
        } catch (_: Exception) {}

        tts = TextToSpeech(context.applicationContext) { status ->
            isInitializing = false
            if (status == TextToSpeech.SUCCESS) {
                val selectedLocale = selectBestSpanishLocale()
                if (selectedLocale != null) {
                    tts?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            abandonFocus()
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            abandonFocus()
                        }
                    })
                    applyGenderVoice()
                    isReady = true
                    pendingMessage?.let {
                        val msg = it
                        pendingMessage = null
                        speakText(msg)
                    }
                } else {
                    isReady = false
                }
            } else {
                isReady = false
            }
        }
    }

    private fun selectBestSpanishLocale(): Locale? {
        val engine = tts ?: return null
        val candidates = listOf(
            Locale("es", "PE"),
            Locale("es", "ES"),
            Locale("es", "MX"),
            Locale("es", "US"),
            Locale("es")
        )
        for (loc in candidates) {
            val res = engine.isLanguageAvailable(loc)
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = loc
                return loc
            }
        }
        return null
    }

    private fun applyGenderVoice() {
        val engine = tts ?: return
        val isFemale = AudioAmountBuilder.getVoiceGender(context) == "f"

        try {
            val spanishVoices = engine.voices?.filter {
                it.locale.language.equals("es", ignoreCase = true)
            }.orEmpty()

            val chosenVoice: Voice? = if (isFemale) {
                spanishVoices.firstOrNull {
                    val n = it.name.lowercase(Locale.US)
                    !it.isNetworkConnectionRequired && (
                        n.contains("female") || n.contains("sfb") || n.contains("ana") ||
                        n.contains("eea") || n.contains("f00") || n.contains("es-us-x-sfb")
                    )
                } ?: spanishVoices.firstOrNull { !it.isNetworkConnectionRequired }
            } else {
                spanishVoices.firstOrNull {
                    val n = it.name.lowercase(Locale.US)
                    !it.isNetworkConnectionRequired && (
                        n.contains("male") || n.contains("esc") || n.contains("eec") ||
                        n.contains("eed") || n.contains("m00") || n.contains("es-us-x-esc") ||
                        n.contains("es-es-x-eec") || n.contains("es-es-x-eed")
                    )
                }
            }

            if (chosenVoice != null) {
                engine.voice = chosenVoice
            }
        } catch (_: Exception) {}

        // Calibración marcada para diferenciar claramente Voz Mujer vs Voz Hombre
        if (isFemale) {
            engine.setPitch(1.14f)
            engine.setSpeechRate(1.02f)
        } else {
            engine.setPitch(0.58f)
            engine.setSpeechRate(0.95f)
        }
    }

    fun announcePayment(amount: Double, serviceName: String, senderName: String) {
        val text = buildSpokenPhrase(amount, serviceName, senderName)
        speakText(text)
    }

    fun speakText(text: String) {
        if (!isReady || tts == null) {
            pendingMessage = text
            initEngine()
            return
        }
        requestFocus()
        applyGenderVoice()

        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "yaplin_${System.currentTimeMillis()}")
        if (result == TextToSpeech.ERROR) {
            isReady = false
            pendingMessage = text
            initEngine()
        }
    }

    fun buildSpokenPhrase(amount: Double, serviceName: String, senderName: String): String {
        val totalCents = (amount * 100.0).roundToInt()
        val soles = totalCents / 100
        val cents = totalCents % 100

        val solesPart = when (soles) {
            0 -> ""
            1 -> "un sol"
            else -> "$soles soles"
        }

        val centsPart = when {
            cents == 0 -> ""
            cents == 1 -> "con un céntimo"
            else -> "con $cents céntimos"
        }

        val amountPhrase = listOf(solesPart, centsPart).filter { it.isNotEmpty() }.joinToString(" ")
        val cleanSender = if (senderName.isNotBlank() && !senderName.equals("Cliente", ignoreCase = true)) {
            " de $senderName"
        } else {
            ""
        }

        return "$serviceName recibido, $amountPhrase$cleanSender"
    }

    private fun requestFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Exception) {}
    }

    private fun abandonFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {}
    }

    fun openInstallTtsData() {
        try {
            val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    fun shutdown() {
        abandonFocus()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
        isReady = false
    }
}
