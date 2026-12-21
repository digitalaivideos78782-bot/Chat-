package com.voicecall.ai.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores app preferences encrypted at rest.
 *
 * If Android Keystore / EncryptedSharedPreferences cannot be initialized, this class
 * deliberately falls back to session-only memory storage instead of writing secrets
 * to an unencrypted SharedPreferences file.
 */
class SettingsStore(context: Context) {

    private val appContext = context.applicationContext
    private val memoryValues: MutableMap<String, Any> = fallbackMemoryValues

    private val encryptedPreferences: SharedPreferences? = try {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        @Suppress("DEPRECATION")
        EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        null
    }

    @Volatile
    private var encryptedStorageAvailable = encryptedPreferences != null

    val isEncryptedStorageAvailable: Boolean
        get() = encryptedStorageAvailable

    @Synchronized
    fun load(): VoiceAppSettings {
        return VoiceAppSettings(
            primaryApiKey = readString(KEY_PRIMARY, ""),
            backupApiKey = readString(KEY_BACKUP, ""),
            selectedModel = readString(KEY_MODEL, DEFAULT_MODEL),
            aiName = readString(KEY_AI_NAME, DEFAULT_AI_NAME),
            userName = readString(KEY_USER_NAME, ""),
            languageCode = readString(KEY_LANGUAGE, DEFAULT_LANGUAGE),
            customPersona = readString(KEY_PERSONA, ""),
            ttsSpeed = readFloat(KEY_TTS_SPEED, 1.0f),
            ttsPitch = readFloat(KEY_TTS_PITCH, 1.0f)
        )
    }

    @Synchronized
    fun save(settings: VoiceAppSettings) {
        val preferences = encryptedPreferences
        if (preferences != null && encryptedStorageAvailable) {
            try {
                val saved = preferences.edit()
                    .putString(KEY_PRIMARY, settings.primaryApiKey)
                    .putString(KEY_BACKUP, settings.backupApiKey)
                    .putString(KEY_MODEL, settings.selectedModel)
                    .putString(KEY_AI_NAME, settings.aiName)
                    .putString(KEY_USER_NAME, settings.userName)
                    .putString(KEY_LANGUAGE, settings.languageCode)
                    .putString(KEY_PERSONA, settings.customPersona)
                    .putFloat(KEY_TTS_SPEED, settings.ttsSpeed)
                    .putFloat(KEY_TTS_PITCH, settings.ttsPitch)
                    .commit()
                if (saved) return
            } catch (_: Exception) {
                // Continue with the in-memory-only fallback below.
            }
        }

        encryptedStorageAvailable = false
        memoryValues[KEY_PRIMARY] = settings.primaryApiKey
        memoryValues[KEY_BACKUP] = settings.backupApiKey
        memoryValues[KEY_MODEL] = settings.selectedModel
        memoryValues[KEY_AI_NAME] = settings.aiName
        memoryValues[KEY_USER_NAME] = settings.userName
        memoryValues[KEY_LANGUAGE] = settings.languageCode
        memoryValues[KEY_PERSONA] = settings.customPersona
        memoryValues[KEY_TTS_SPEED] = settings.ttsSpeed
        memoryValues[KEY_TTS_PITCH] = settings.ttsPitch
    }

    private fun readString(key: String, default: String): String {
        if (encryptedStorageAvailable) {
            try {
                return encryptedPreferences?.getString(key, default) ?: default
            } catch (_: Exception) {
                encryptedStorageAvailable = false
            }
        }
        return memoryValues[key] as? String ?: default
    }

    private fun readFloat(key: String, default: Float): Float {
        if (encryptedStorageAvailable) {
            try {
                return encryptedPreferences?.getFloat(key, default) ?: default
            } catch (_: Exception) {
                encryptedStorageAvailable = false
            }
        }
        return memoryValues[key] as? Float ?: default
    }

    companion object {
        // Shared across SettingsStore instances for this process only; never written unencrypted.
        private val fallbackMemoryValues: MutableMap<String, Any> =
            java.util.concurrent.ConcurrentHashMap()

        private const val PREFS_NAME = "voice_call_ai_secure_preferences"
        private const val KEY_PRIMARY = "primary_api_key"
        private const val KEY_BACKUP = "backup_api_key"
        private const val KEY_MODEL = "selected_model"
        private const val KEY_AI_NAME = "ai_name"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_LANGUAGE = "language_code"
        private const val KEY_PERSONA = "custom_persona"
        private const val KEY_TTS_SPEED = "tts_speed"
        private const val KEY_TTS_PITCH = "tts_pitch"

        const val DEFAULT_MODEL = "openrouter/free"
        const val DEFAULT_AI_NAME = "Mitra"
        const val DEFAULT_LANGUAGE = "hi-IN"
    }
}

data class VoiceAppSettings(
    val primaryApiKey: String = "",
    val backupApiKey: String = "",
    val selectedModel: String = SettingsStore.DEFAULT_MODEL,
    val aiName: String = SettingsStore.DEFAULT_AI_NAME,
    val userName: String = "",
    val languageCode: String = SettingsStore.DEFAULT_LANGUAGE,
    val customPersona: String = "",
    val ttsSpeed: Float = 1.0f,
    val ttsPitch: Float = 1.0f
) {
    override fun toString(): String =
        "VoiceAppSettings(primaryApiKey=REDACTED, backupApiKey=REDACTED, " +
            "selectedModel=$selectedModel, aiName=$aiName, userName=$userName, " +
            "languageCode=$languageCode, customPersona=$customPersona, " +
            "ttsSpeed=$ttsSpeed, ttsPitch=$ttsPitch)"
}
