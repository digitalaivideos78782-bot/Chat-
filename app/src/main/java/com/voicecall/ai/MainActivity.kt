package com.voicecall.ai

import android.Manifest
import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.voicecall.ai.api.ChatMessage
import com.voicecall.ai.api.ConversationHistory
import com.voicecall.ai.api.OpenRouterClient
import com.voicecall.ai.api.TtsTextCleaner
import com.voicecall.ai.audio.CallAudioController
import com.voicecall.ai.audio.VoiceRecognizerManager
import com.voicecall.ai.audio.VoiceSpeakerManager
import com.voicecall.ai.call.CallState
import com.voicecall.ai.call.CallStateMachine
import com.voicecall.ai.security.SettingsStore
import com.voicecall.ai.security.VoiceAppSettings
import com.voicecall.ai.ui.SettingsActivity
import java.util.Locale
import kotlin.math.roundToInt

/** Live two-way voice conversation screen. Speech services remain local Android APIs. */
class MainActivity : AppCompatActivity() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val callState = CallStateMachine()
    private val history = ConversationHistory()
    private val apiClient = OpenRouterClient()

    private lateinit var settingsStore: SettingsStore
    private var currentSettings = VoiceAppSettings()
    private var recognizer: VoiceRecognizerManager? = null
    private var speaker: VoiceSpeakerManager? = null
    private var audioController: CallAudioController? = null

    private lateinit var timerView: TextView
    private lateinit var languageView: TextView
    private lateinit var modelView: TextView
    private lateinit var statusView: TextView
    private lateinit var ringView: PulseRingView
    private lateinit var transcriptText: TextView
    private lateinit var transcriptScroll: ScrollView
    private lateinit var transcriptToggle: MaterialButton
    private lateinit var callButton: MaterialButton
    private lateinit var muteButton: MaterialButton
    private lateinit var interruptButton: MaterialButton
    private lateinit var speakerButton: MaterialButton

    private var transcriptExpanded = false
    private var transcriptContent = StringBuilder()
    private var callStartedAt = 0L
    private var callElapsedMs = 0L
    private var requestGeneration = 0L
    private var released = false

    private val timerRunnable = object : Runnable {
        override fun run() {
            if (!callState.isCallActive) return
            val elapsed = SystemClock.elapsedRealtime() - callStartedAt
            timerView.text = formatDuration(callElapsedMs + elapsed)
            mainHandler.postDelayed(this, TIMER_TICK_MS)
        }
    }

    private val microphonePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                beginCallAfterPermission()
            } else {
                showPermissionDeniedDialog()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = SettingsStore(applicationContext)
        currentSettings = settingsStore.load()

        window.statusBarColor = ContextCompat.getColor(this, R.color.background)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.background)
        setContentView(buildCallScreen())
        updateUi()
    }

    override fun onPause() {
        if (callState.isCallActive) endCall()
        releaseVoiceEngines()
        super.onPause()
    }

    override fun onDestroy() {
        if (callState.isCallActive) endCall()
        releaseVoiceEngines()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildCallScreen(): View {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(color(R.color.background))
            isFillViewport = true
            clipToPadding = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(24))
        }
        scroll.addView(root, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        timerView = TextView(this).apply {
            text = "00:00"
            textSize = 19f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(R.color.text_primary))
        }
        top.addView(timerView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val settingsButton = MaterialButton(
            this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.settings)
            isAllCaps = false
            setTextColor(color(R.color.text_primary))
            strokeColor = android.content.res.ColorStateList.valueOf(color(R.color.outline))
            cornerRadius = dp(13)
            insetTop = 0
            insetBottom = 0
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        top.addView(settingsButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)
        ))
        root.addView(top, matchWrap())

        languageView = TextView(this).apply {
            textSize = 12f
            setTextColor(color(R.color.text_secondary))
            setPadding(0, dp(10), 0, dp(3))
        }
        modelView = TextView(this).apply {
            textSize = 12f
            setTextColor(color(R.color.text_secondary))
        }
        root.addView(languageView, matchWrap())
        root.addView(modelView, matchWrap())

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(16))
        }
        ringView = PulseRingView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(230), dp(230))
        }
        hero.addView(ringView)
        statusView = TextView(this).apply {
            textSize = 21f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(R.color.text_primary))
            setPadding(0, dp(8), 0, dp(4))
        }
        hero.addView(statusView, matchWrap())
        root.addView(hero, matchWrap())

        val transcriptCard = MaterialCardView(this).apply {
            radius = dp(18).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(color(R.color.surface))
            strokeWidth = dp(1)
            strokeColor = color(R.color.outline)
            useCompatPadding = false
        }
        val transcriptContentLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(12))
        }
        transcriptToggle = MaterialButton(this).apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(color(R.color.surface))
            text = getString(R.string.show_transcript)
            isAllCaps = false
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(color(R.color.text_primary))
            setOnClickListener {
                transcriptExpanded = !transcriptExpanded
                updateTranscriptVisibility()
            }
        }
        transcriptContentLayout.addView(transcriptToggle, matchWrap())
        transcriptScroll = ScrollView(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(170)
            )
        }
        transcriptText = TextView(this).apply {
            text = getString(R.string.transcript_empty)
            textSize = 13f
            setTextColor(color(R.color.text_secondary))
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        transcriptScroll.addView(transcriptText)
        transcriptContentLayout.addView(transcriptScroll)
        transcriptCard.addView(transcriptContentLayout)
        root.addView(transcriptCard, fullWidthWithTopMargin(dp(6)))

        callButton = createButton(getString(R.string.start_voice_call), primary = true) {
            onCallButtonPressed()
        }
        root.addView(callButton, fullWidthWithTopMargin(dp(18)))

        val controlsOne = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        muteButton = createButton(getString(R.string.mute)) { onMutePressed() }
        interruptButton = createButton(getString(R.string.interrupt)) { onInterruptPressed() }
        controlsOne.addView(muteButton, LinearLayout.LayoutParams(0, dp(52), 1f).apply {
            marginEnd = dp(8)
        })
        controlsOne.addView(interruptButton, LinearLayout.LayoutParams(0, dp(52), 1f))
        root.addView(controlsOne, fullWidthWithTopMargin(dp(10)))

        speakerButton = createButton(getString(R.string.speaker)) { onSpeakerPressed() }
        root.addView(speakerButton, fullWidthWithTopMargin(dp(10)))

        return scroll
    }

    private fun createButton(
        label: String,
        primary: Boolean = false,
        onClick: () -> Unit
    ): MaterialButton {
        return MaterialButton(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            cornerRadius = dp(15)
            insetTop = 0
            insetBottom = 0
            minHeight = dp(50)
            if (primary) {
                setTextColor(color(R.color.on_primary))
                backgroundTintList = android.content.res.ColorStateList.valueOf(color(R.color.primary))
            } else {
                setTextColor(color(R.color.text_primary))
                strokeColor = android.content.res.ColorStateList.valueOf(color(R.color.outline))
                backgroundTintList = android.content.res.ColorStateList.valueOf(color(R.color.surface))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun onCallButtonPressed() {
        when {
            callState.state == CallState.IDLE -> {
                currentSettings = settingsStore.load()
                if (currentSettings.primaryApiKey.isBlank()) {
                    showMissingKeyDialog()
                    return
                }
                if (ContextCompat.checkSelfPermission(
                        this, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    beginCallAfterPermission()
                } else {
                    microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            callState.state == CallState.ERROR -> retryAfterError()

            else -> endCall()
        }
    }

    private fun beginCallAfterPermission() {
        currentSettings = settingsStore.load()
        if (currentSettings.primaryApiKey.isBlank()) {
            showMissingKeyDialog()
            return
        }

        ensureVoiceEngines()
        val started = when (callState.state) {
            CallState.IDLE -> callState.startCall()
            CallState.ERROR -> callState.recoverFromError()
            else -> false
        }
        if (!started) return

        history.clear()
        transcriptContent = StringBuilder()
        transcriptText.text = getString(R.string.transcript_empty)
        callElapsedMs = 0L
        callStartedAt = SystemClock.elapsedRealtime()

        audioController?.startCall()
        updateUi()
        startTimer()
        recognizer?.startListening()
    }

    private fun ensureVoiceEngines() {
        if (released) released = false
        if (recognizer == null) {
            recognizer = VoiceRecognizerManager(
                context = this,
                languageCode = currentSettings.languageCode,
                shouldKeepListening = { callState.state == CallState.LISTENING },
                onPartialResult = { text ->
                    if (callState.state == CallState.LISTENING) {
                        statusView.text = "$text…"
                    }
                },
                onFinalResult = { text -> handleRecognizedText(text) },
                onRecoverableError = { error ->
                    if (callState.state == CallState.LISTENING) {
                        statusView.text = getString(R.string.speech_error)
                    }
                },
                onFatalError = { error ->
                    runOnUiThread {
                        if (callState.fail()) {
                            updateUi()
                            Toast.makeText(
                                this,
                                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                                    getString(R.string.permission_denied)
                                } else {
                                    getString(R.string.recognizer_unavailable)
                                },
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            )
        }
        if (speaker == null) {
            speaker = VoiceSpeakerManager(
                context = this,
                languageCode = currentSettings.languageCode,
                speechRate = currentSettings.ttsSpeed,
                pitch = currentSettings.ttsPitch,
                onReady = { },
                onDone = { onAiSpeechDone() },
                onError = {
                    runOnUiThread {
                        if (callState.fail()) {
                            updateUi()
                            Toast.makeText(this, getString(R.string.tts_error), Toast.LENGTH_LONG).show()
                        }
                    }
                }
            )
        }
        if (audioController == null) {
            val audioManager = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
            audioController = CallAudioController(audioManager, window)
        }
    }

    private fun handleRecognizedText(text: String) {
        if (!callState.beginThinking()) return
        recognizer?.stopListening()
        val thisRequest = ++requestGeneration
        appendTranscript("You", text)
        updateUi()

        val messages = history.messages().toMutableList()
        messages[0] = ChatMessage(
            "system",
            ConversationHistory.buildSystemPrompt(
                aiName = currentSettings.aiName,
                userName = currentSettings.userName,
                languageCode = currentSettings.languageCode,
                customPersona = currentSettings.customPersona
            )
        )

        Thread {
            try {
                val response = apiClient.sendMessage(
                    primaryApiKey = currentSettings.primaryApiKey,
                    backupApiKey = currentSettings.backupApiKey.takeIf { it.isNotBlank() },
                    model = currentSettings.selectedModel,
                    messages = messages + ChatMessage("user", text)
                )
                runOnUiThread {
                    if (callState.state != CallState.THINKING || thisRequest != requestGeneration) {
                        return@runOnUiThread
                    }
                    history.addTurn(text, response)
                    appendTranscript(currentSettings.aiName, response)
                    if (callState.beginSpeaking()) {
                        updateUi()
                        speaker?.speak(TtsTextCleaner.clean(response))
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    if (thisRequest != requestGeneration || callState.state != CallState.THINKING) {
                        return@runOnUiThread
                    }
                    if (callState.fail()) {
                        updateUi()
                        Toast.makeText(this, getString(R.string.ai_error), Toast.LENGTH_LONG).show()
                    }
                }
            }
        }.start()
    }

    private fun onAiSpeechDone() {
        if (!callState.finishSpeaking()) return
        updateUi()
        recognizer?.startListening()
    }

    private fun onMutePressed() {
        when (callState.state) {
            CallState.LISTENING -> {
                if (callState.mute()) {
                    recognizer?.stopListening()
                    updateUi()
                }
            }
            CallState.MUTED -> {
                if (callState.unmute()) {
                    updateUi()
                    recognizer?.startListening()
                }
            }
            else -> Unit
        }
    }

    private fun onInterruptPressed() {
        when (callState.state) {
            CallState.SPEAKING, CallState.THINKING -> {
                if (callState.interrupt()) {
                    requestGeneration++
                    speaker?.stop()
                    updateUi()
                    recognizer?.restartListening()
                }
            }
            CallState.LISTENING -> recognizer?.restartListening()
            CallState.ERROR -> retryAfterError()
            else -> Unit
        }
    }

    private fun onSpeakerPressed() {
        val enabled = audioController?.toggleSpeaker() ?: false
        speakerButton.text = if (enabled) getString(R.string.earpiece) else getString(R.string.speaker)
    }

    private fun retryAfterError() {
        if (!callState.recoverFromError()) return
        requestGeneration++
        updateUi()
        recognizer?.startListening()
    }

    private fun endCall() {
        requestGeneration++
        if (callState.state != CallState.IDLE) callState.endCall()
        val now = SystemClock.elapsedRealtime()
        if (callStartedAt > 0L) {
            callElapsedMs += now - callStartedAt
            callStartedAt = 0L
        }
        mainHandler.removeCallbacks(timerRunnable)
        recognizer?.stopListening()
        speaker?.stop()
        audioController?.endCall()
        updateUi()
    }

    private fun releaseVoiceEngines() {
        recognizer?.release()
        recognizer = null
        speaker?.release()
        speaker = null
        audioController?.endCall()
        audioController = null
        released = true
    }

    private fun showPermissionDeniedDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.permission_title))
            .setMessage(getString(R.string.permission_message))
            .setPositiveButton(getString(R.string.open_app_settings)) { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.fromParts("package", packageName, null)
                })
            }
            .setNegativeButton(getString(R.string.not_now), null)
            .show()
    }

    private fun showMissingKeyDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.missing_key_title))
            .setMessage(getString(R.string.missing_key_message))
            .setPositiveButton(getString(R.string.open_settings)) { _, _ ->
                startActivity(Intent(this, SettingsActivity::class.java))
            }
            .setNegativeButton(getString(R.string.not_now), null)
            .show()
    }

    private fun appendTranscript(who: String, text: String) {
        transcriptContent.append(who).append(": ").append(text.trim()).append("\n\n")
        transcriptText.text = transcriptContent.toString().trim()
        if (transcriptExpanded) {
            transcriptScroll.post { transcriptScroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun updateTranscriptVisibility() {
        transcriptScroll.visibility = if (transcriptExpanded) View.VISIBLE else View.GONE
        transcriptToggle.text = getString(
            if (transcriptExpanded) R.string.hide_transcript else R.string.show_transcript
        )
    }

    private fun updateUi() {
        if (!::statusView.isInitialized) return

        val state = callState.state
        val (status, stateColor) = when (state) {
            CallState.IDLE -> getString(R.string.call_ready) to color(R.color.call_idle)
            CallState.LISTENING -> getString(R.string.call_listening) to color(R.color.call_listening)
            CallState.THINKING -> getString(R.string.call_thinking) to color(R.color.call_thinking)
            CallState.SPEAKING -> getString(R.string.call_speaking) to color(R.color.call_speaking)
            CallState.MUTED -> getString(R.string.call_muted) to color(R.color.call_muted)
            CallState.ERROR -> getString(R.string.call_error) to color(R.color.call_error)
        }
        statusView.text = status
        ringView.setState(state, stateColor)
        callButton.text = when (state) {
            CallState.IDLE -> getString(R.string.start_voice_call)
            CallState.ERROR -> getString(R.string.retry_call)
            else -> getString(R.string.end_voice_call)
        }
        muteButton.text = if (state == CallState.MUTED) {
            getString(R.string.unmute)
        } else {
            getString(R.string.mute)
        }
        muteButton.isEnabled = state == CallState.LISTENING || state == CallState.MUTED
        interruptButton.isEnabled = state == CallState.LISTENING ||
            state == CallState.THINKING || state == CallState.SPEAKING || state == CallState.ERROR
        speakerButton.isEnabled = callState.isCallActive
        speakerButton.text = if (audioController?.isSpeakerEnabled() == true) {
            getString(R.string.earpiece)
        } else {
            getString(R.string.speaker)
        }

        currentSettings = settingsStore.load()
        languageView.text = "LANGUAGE  •  " + currentSettings.languageCode
        modelView.text = "MODEL  •  " + currentSettings.selectedModel
        if (state == CallState.IDLE) {
            timerView.text = formatDuration(callElapsedMs)
        }
    }

    private fun startTimer() {
        mainHandler.removeCallbacks(timerRunnable)
        mainHandler.post(timerRunnable)
    }

    private fun formatDuration(milliseconds: Long): String {
        val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    private fun color(resourceId: Int): Int = ContextCompat.getColor(this, resourceId)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun fullWidthWithTopMargin(margin: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply {
        topMargin = margin
    }

    private inner class PulseRingView(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var ringColor: Int = color(R.color.call_idle)
        private var phase = 0f
        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1_650L
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
        }

        init {
            animator.start()
        }

        fun setState(state: CallState, newColor: Int) {
            ringColor = newColor
            animator.duration = if (state == CallState.SPEAKING) 850L else 1_650L
            if (!animator.isStarted) animator.start()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerX = width / 2f
            val centerY = height / 2f
            val baseRadius = minOf(width, height) * 0.29f
            val pulse = 0.90f + phase * 0.12f

            paint.style = Paint.Style.FILL
            paint.color = ringColor
            paint.alpha = 18
            canvas.drawCircle(centerX, centerY, baseRadius * (1.38f + phase * 0.18f), paint)
            paint.alpha = 34
            canvas.drawCircle(centerX, centerY, baseRadius * (1.18f + phase * 0.12f), paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2).toFloat()
            paint.alpha = 150
            canvas.drawCircle(centerX, centerY, baseRadius * pulse, paint)
            paint.strokeWidth = dp(1).toFloat()
            paint.alpha = 75
            canvas.drawCircle(centerX, centerY, baseRadius * 1.16f, paint)

            paint.style = Paint.Style.FILL
            paint.alpha = 235
            canvas.drawCircle(centerX, centerY, baseRadius * 0.78f, paint)
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            paint.textSize = dp(46).toFloat()
            canvas.drawText("♪", centerX, centerY + dp(16), paint)
        }

        override fun onDetachedFromWindow() {
            animator.cancel()
            super.onDetachedFromWindow()
        }
    }

    companion object {
        private const val TIMER_TICK_MS = 1_000L
    }
}
