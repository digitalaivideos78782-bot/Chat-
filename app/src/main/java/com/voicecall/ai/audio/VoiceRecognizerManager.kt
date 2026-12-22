package com.voicecall.ai.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Owns Android SpeechRecognizer on the main thread.
 * Recoverable no-match/timeout/busy responses are retried while the call remains
 * in LISTENING. The owner supplies the state guard through shouldKeepListening.
 */
class VoiceRecognizerManager(
    context: Context,
    private val languageCode: String,
    private val shouldKeepListening: () -> Boolean,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onRecoverableError: (Int) -> Unit,
    private val onFatalError: (Int) -> Unit
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var generation = 0
    private var active = false
    private var listening = false
    private var released = false

    fun startListening() {
        if (released || active || !shouldKeepListening()) return
        active = true
        startInternal()
    }

    /** Restart listening after a user presses Interrupt / Tap to Speak. */
    fun restartListening() {
        if (released || !shouldKeepListening()) return
        active = true
        handler.removeCallbacksAndMessages(null)
        recreateRecognizer()
        handler.postDelayed({ startInternal() }, RESTART_DELAY_MS)
    }

    fun stopListening() {
        active = false
        listening = false
        handler.removeCallbacksAndMessages(null)
        recreateRecognizer()
    }

    fun release() {
        if (released) return
        released = true
        active = false
        listening = false
        handler.removeCallbacksAndMessages(null)
        destroyRecognizer()
    }

    private fun startInternal() {
        if (released || !active || listening || !shouldKeepListening()) return
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            active = false
            onFatalError(SpeechRecognizer.ERROR_CLIENT)
            return
        }

        val instance = ensureRecognizer() ?: run {
            active = false
            onFatalError(SpeechRecognizer.ERROR_CLIENT)
            return
        }

        val locale = parseLocale(languageCode)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)
        }

        try {
            listening = true
            instance.startListening(intent)
        } catch (_: SecurityException) {
            listening = false
            active = false
            onFatalError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        } catch (_: RuntimeException) {
            listening = false
            onRecoverableError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
            scheduleRetry(RECOGNIZER_BUSY_RETRY_MS, recreate = true)
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        return try {
            val currentGeneration = ++generation
            SpeechRecognizer.createSpeechRecognizer(appContext).also { created ->
                created.setRecognitionListener(createListener(currentGeneration))
                recognizer = created
            }
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun createListener(listenerGeneration: Int): RecognitionListener {
        fun isCurrent(): Boolean = !released && listenerGeneration == generation

        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                listening = false
            }

            override fun onError(error: Int) {
                if (!isCurrent()) return
                listening = false
                if (!active || !shouldKeepListening()) return

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        onRecoverableError(error)
                        scheduleRetry(NO_MATCH_RETRY_MS, recreate = false)
                    }

                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        onRecoverableError(error)
                        scheduleRetry(RECOGNIZER_BUSY_RETRY_MS, recreate = true)
                    }

                    else -> {
                        active = false
                        onFatalError(error)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                if (!isCurrent()) return
                listening = false
                if (!active || !shouldKeepListening()) return
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (text.isBlank()) {
                    onRecoverableError(SpeechRecognizer.ERROR_NO_MATCH)
                    scheduleRetry(NO_MATCH_RETRY_MS, recreate = false)
                } else {
                    active = false
                    handler.removeCallbacksAndMessages(null)
                    onFinalResult(text)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!isCurrent() || !active || !shouldKeepListening()) return
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (text.isNotBlank()) onPartialResult(text)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    private fun scheduleRetry(delayMs: Long, recreate: Boolean) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (released || !active || !shouldKeepListening()) return@postDelayed
            if (recreate) recreateRecognizer()
            startInternal()
        }, delayMs)
    }

    private fun recreateRecognizer() {
        destroyRecognizer()
        if (released) return
        val currentGeneration = ++generation
        try {
            val created = SpeechRecognizer.createSpeechRecognizer(appContext)
            created.setRecognitionListener(createListener(currentGeneration))
            recognizer = created
        } catch (_: RuntimeException) {
            recognizer = null
        }
    }

    private fun destroyRecognizer() {
        generation++
        val current = recognizer
        recognizer = null
        try {
            current?.cancel()
            current?.destroy()
        } catch (_: RuntimeException) {
            // A recognizer implementation may already have been torn down by Android.
        }
    }

    private fun parseLocale(code: String): Locale {
        return when (code) {
            "en-IN" -> Locale("en", "IN")
            else -> Locale("hi", "IN")
        }
    }

    companion object {
        private const val NO_MATCH_RETRY_MS = 450L
        private const val RECOGNIZER_BUSY_RETRY_MS = 750L
        private const val RESTART_DELAY_MS = 300L
    }
}
