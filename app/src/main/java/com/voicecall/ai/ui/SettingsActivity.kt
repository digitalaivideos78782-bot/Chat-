package com.voicecall.ai.ui

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.voicecall.ai.R
import com.voicecall.ai.api.FreeModel
import com.voicecall.ai.api.OpenRouterClient
import com.voicecall.ai.security.SettingsStore
import com.voicecall.ai.security.VoiceAppSettings
import kotlin.math.roundToInt

/** Settings for local OpenRouter credentials and AI personality. */
class SettingsActivity : AppCompatActivity() {

    private lateinit var settingsStore: SettingsStore
    private lateinit var primaryKeyInput: TextInputEditText
    private lateinit var backupKeyInput: TextInputEditText
    private lateinit var modelInput: TextInputEditText
    private lateinit var aiNameInput: TextInputEditText
    private lateinit var userNameInput: TextInputEditText
    private lateinit var personaInput: TextInputEditText
    private lateinit var languageSpinner: Spinner
    private lateinit var speedSeekBar: SeekBar
    private lateinit var pitchSeekBar: SeekBar
    private lateinit var speedValue: TextView
    private lateinit var pitchValue: TextView
    private lateinit var fetchModelsButton: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = SettingsStore(applicationContext)
        window.statusBarColor = ContextCompat.getColor(this, R.color.background)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.background)
        setContentView(buildScreen(settingsStore.load()))
    }

    private fun buildScreen(settings: VoiceAppSettings): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(color(R.color.background))
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(32))
        }
        scroll.addView(content, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        content.addView(TextView(this).apply {
            text = getString(R.string.settings_title)
            textSize = 29f
            setTextColor(color(R.color.text_primary))
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }, matchWrap())
        content.addView(TextView(this).apply {
            text = getString(R.string.settings_subtitle)
            textSize = 14f
            setTextColor(color(R.color.text_secondary))
            setPadding(0, dp(6), 0, dp(20))
        }, matchWrap())

        primaryKeyInput = addField(
            content, getString(R.string.primary_api_key), getString(R.string.api_key_hint),
            settings.primaryApiKey, password = true
        )
        backupKeyInput = addField(
            content, getString(R.string.backup_api_key), getString(R.string.api_key_hint),
            settings.backupApiKey, password = true
        )

        addSectionTitle(content, getString(R.string.model_id))
        modelInput = addField(
            content, "", "openrouter/free", settings.selectedModel, topSpacing = 0
        )
        fetchModelsButton = MaterialButton(this).apply {
            text = getString(R.string.fetch_free_models)
            isAllCaps = false
            setOnClickListener { fetchFreeModels() }
        }
        content.addView(fetchModelsButton, fullWidthWithTopMargin(dp(10)))

        aiNameInput = addField(
            content, getString(R.string.ai_name), getString(R.string.default_ai_name),
            settings.aiName
        )
        userNameInput = addField(
            content, getString(R.string.user_name), "Your name", settings.userName
        )

        addSectionTitle(content, getString(R.string.language))
        languageSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SettingsActivity,
                android.R.layout.simple_spinner_item,
                listOf(getString(R.string.default_language), getString(R.string.english_language))
            ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(if (settings.languageCode == "en-IN") 1 else 0)
        }
        content.addView(languageSpinner, fullWidthWithTopMargin(dp(4)))

        personaInput = addField(
            content, getString(R.string.talking_style),
            "E.g. funny, calm, supportive, like a close friend",
            settings.customPersona, multiline = true
        )

        addSectionTitle(content, getString(R.string.tts_speed))
        speedValue = valueLabel(settings.ttsSpeed)
        content.addView(speedValue, matchWrap())
        speedSeekBar = slider(settings.ttsSpeed) { value ->
            speedValue.text = "Speed: " + oneDecimal(value) + "×"
        }
        content.addView(speedSeekBar, fullWidthWithTopMargin(dp(2)))

        addSectionTitle(content, getString(R.string.tts_pitch))
        pitchValue = valueLabel(settings.ttsPitch)
        content.addView(pitchValue, matchWrap())
        pitchSeekBar = slider(settings.ttsPitch) { value ->
            pitchValue.text = "Pitch: " + oneDecimal(value) + "×"
        }
        content.addView(pitchSeekBar, fullWidthWithTopMargin(dp(2)))

        if (!settingsStore.isEncryptedStorageAvailable) {
            content.addView(TextView(this).apply {
                text = getString(R.string.encrypted_storage_unavailable)
                textSize = 12f
                setTextColor(color(R.color.text_secondary))
                setPadding(0, dp(12), 0, dp(6))
            }, matchWrap())
        }

        val saveButton = MaterialButton(this).apply {
            text = getString(R.string.save_settings)
            isAllCaps = false
            setOnClickListener { saveSettings() }
        }
        content.addView(saveButton, fullWidthWithTopMargin(dp(22)))

        return scroll
    }

    private fun addField(
        parent: LinearLayout,
        title: String,
        hint: String,
        value: String,
        password: Boolean = false,
        multiline: Boolean = false,
        topSpacing: Int = dp(14)
    ): TextInputEditText {
        if (title.isNotBlank()) addSectionTitle(parent, title, topSpacing)

        val inputLayout = TextInputLayout(this).apply {
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_FILLED
            boxBackgroundColor = color(R.color.surface)
            setHintTextColor(android.content.res.ColorStateList.valueOf(color(R.color.text_secondary)))
            if (password) {
                endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
            }
        }
        val input = TextInputEditText(inputLayout.context).apply {
            setText(value)
            this.hint = hint
            textSize = 15f
            setTextColor(color(R.color.text_primary))
            setHintTextColor(color(R.color.text_secondary))
            if (password) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                isSingleLine = true
            } else if (multiline) {
                inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                minLines = 3
                maxLines = 5
                gravity = Gravity.TOP
            } else {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                isSingleLine = true
            }
        }
        inputLayout.addView(input, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        parent.addView(inputLayout, fullWidthWithTopMargin(dp(4)))
        return input
    }

    private fun addSectionTitle(parent: LinearLayout, title: String, topSpacing: Int = dp(16)) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 13f
            setTextColor(color(R.color.text_primary))
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(0, dp(2), 0, dp(2))
        }, fullWidthWithTopMargin(topSpacing))
    }

    private fun valueLabel(value: Float): TextView {
        return TextView(this).apply {
            textSize = 13f
            setTextColor(color(R.color.text_secondary))
            text = oneDecimal(value) + "×"
        }
    }

    private fun slider(value: Float, onValueChanged: (Float) -> Unit): SeekBar {
        val progress = ((value.coerceIn(0.5f, 2.0f) - 0.5f) * 10f).roundToInt()
        return SeekBar(this).apply {
            max = 15
            this.progress = progress
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    onValueChanged(0.5f + progress / 10f)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
    }

    private fun fetchFreeModels() {
        val current = settingsStore.load()
        val primary = primaryKeyInput.text?.toString()?.trim().orEmpty()
        if (primary.isBlank()) {
            Toast.makeText(this, getString(R.string.primary_key_required_for_fetch), Toast.LENGTH_LONG).show()
            return
        }
        if (!primary.startsWith("sk-or-")) {
            Toast.makeText(this, getString(R.string.enter_api_key), Toast.LENGTH_LONG).show()
            return
        }

        fetchModelsButton.isEnabled = false
        fetchModelsButton.text = getString(R.string.fetching_models)
        Thread {
            try {
                val backup = backupKeyInput.text?.toString()?.trim()?.takeIf { it.isNotBlank() }
                val models = OpenRouterClient().fetchFreeModels(primary, backup)
                runOnUiThread {
                    fetchModelsButton.isEnabled = true
                    fetchModelsButton.text = getString(R.string.fetch_free_models)
                    showModels(models)
                }
            } catch (_: Exception) {
                runOnUiThread {
                    fetchModelsButton.isEnabled = true
                    fetchModelsButton.text = getString(R.string.fetch_free_models)
                    Toast.makeText(this, getString(R.string.model_fetch_failed), Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun showModels(models: List<FreeModel>) {
        if (models.isEmpty()) {
            Toast.makeText(this, getString(R.string.no_free_models), Toast.LENGTH_LONG).show()
            return
        }
        val labels = models.map { model -> model.name + "\n" + model.id }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.select_free_model))
            .setItems(labels) { _, index -> modelInput.setText(models[index].id) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun saveSettings() {
        val primary = primaryKeyInput.text?.toString()?.trim().orEmpty()
        val backup = backupKeyInput.text?.toString()?.trim().orEmpty()
        if ((primary.isNotEmpty() && !primary.startsWith("sk-or-")) ||
            (backup.isNotEmpty() && !backup.startsWith("sk-or-"))
        ) {
            Toast.makeText(this, getString(R.string.enter_api_key), Toast.LENGTH_LONG).show()
            return
        }

        val selectedLanguage = if (languageSpinner.selectedItemPosition == 1) "en-IN" else "hi-IN"
        val updated = VoiceAppSettings(
            primaryApiKey = primary,
            backupApiKey = backup,
            selectedModel = modelInput.text?.toString()?.trim().orEmpty().ifBlank { "openrouter/free" },
            aiName = aiNameInput.text?.toString()?.trim().orEmpty().ifBlank { "Mitra" },
            userName = userNameInput.text?.toString()?.trim().orEmpty(),
            languageCode = selectedLanguage,
            customPersona = personaInput.text?.toString()?.trim().orEmpty(),
            ttsSpeed = 0.5f + speedSeekBar.progress / 10f,
            ttsPitch = 0.5f + pitchSeekBar.progress / 10f
        )
        settingsStore.save(updated)

        val message = if (settingsStore.isEncryptedStorageAvailable) {
            getString(R.string.settings_saved)
        } else {
            getString(R.string.encrypted_storage_unavailable)
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun oneDecimal(value: Float): String = String.format(java.util.Locale.US, "%.1f", value)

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
}
