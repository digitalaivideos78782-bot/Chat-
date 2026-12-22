package com.voicecall.ai.audio

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale
import java.util.UUID

/** Owns Android TextToSpeech, selecting a matching India voice when available. */
class VoiceSpeakerManager(
    context: Context,
    private val languageCode: String,
    private val speechRate: Float,
    private val pitch: Float,
    private val onReady: () -> Unit,
    private val onDone: () -> Unit,
    private val onError: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var engine: TextToSpeech? = null
    private var initialized = false
    private var released = false
    private var pendingText: String? = null
    private var activeUtteranceId: String? = null

    init {
        engine = TextToSpeech(appContext) { status ->
            if (released) return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                onError()
                return@TextToSpeech
            }

            val tts = engine ?: return@TextToSpeech
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            val targetLocale = requestedLocale()
            val languageStatus = tts.setLanguage(targetLocale)
            selectBestVoice(tts, targetLocale)
            tts.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
            tts.setPitch(pitch.coerceIn(0.5f, 2.0f))
            initialized = languageStatus != TextToSpeech.LANG_MISSING_DATA &&
                languageStatus != TextToSpeech.LANG_NOT_SUPPORTED

            if (!initialized) {
                val fallback = Locale.getDefault()
                val fallbackStatus = tts.setLanguage(fallback)
                selectBestVoice(tts, fallback)
                initialized = fallbackStatus != TextToSpeech.LANG_MISSING_DATA &&
                    fallbackStatus != TextToSpeech.LANG_NOT_SUPPORTED
            }

            if (initialized) {
                installProgressListener(tts)
                onReady()
                pendingText?.also {
                    pendingText = null
                    speak(it)
                }
            } else {
                onError()
            }
        }
    }

    fun speak(text: String) {
        if (released || text.isBlank()) return
        if (!initialized) {
            pendingText = text
            return
        }

        val tts = engine ?: return
        val utteranceId = UUID.randomUUID().toString()
        activeUtteranceId = utteranceId
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            activeUtteranceId = null
            onError()
        }
    }

    fun stop() {
        pendingText = null
        activeUtteranceId = null
        try {
            engine?.stop()
        } catch (_: RuntimeException) {
            // Ignore shutdown races.
        }
    }

    fun release() {
        if (released) return
        released = true
        pendingText = null
        activeUtteranceId = null
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (_: RuntimeException) {
            // TTS service may already be disconnected.
        }
        engine = null
        initialized = false
    }

    private fun installProgressListener(tts: TextToSpeech) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                if (utteranceId != activeUtteranceId || released) return
                activeUtteranceId = null
                mainHandler.post {
                    if (!released) onDone()
                }
            }

            override fun onError(utteranceId: String?) {
                handleUtteranceError(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleUtteranceError(utteranceId)
            }
        })
    }

    private fun handleUtteranceError(utteranceId: String?) {
        if (utteranceId != activeUtteranceId || released) return
        activeUtteranceId = null
        mainHandler.post {
            if (!released) onError()
        }
    }

    private fun selectBestVoice(tts: TextToSpeech, locale: Locale) {
        val voices = tts.voices ?: return
        val best = voices
            .filter { it.locale.language == locale.language }
            .sortedWith(
                compareBy<Voice> { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
                    .thenBy { it.latency }
            )
            .firstOrNull { it.locale.country == "IN" }
            ?: voices
                .filter { it.locale.language == locale.language }
                .sortedWith(
                    compareBy<Voice> { it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality }
                )
                .firstOrNull()
        if (best != null) {
            try {
                tts.voice = best
            } catch (_: RuntimeException) {
                // Keep the engine's default voice if a vendor TTS rejects this voice.
            }
        }
    }

    private fun requestedLocale(): Locale {
        return if (languageCode == "en-IN") Locale("en", "IN") else Locale("hi", "IN")
    }
}
