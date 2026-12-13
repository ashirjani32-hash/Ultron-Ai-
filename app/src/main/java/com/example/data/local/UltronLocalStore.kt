package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ultronDataStore by preferencesDataStore(name = "ultron_local_prefs")

data class UltronLocalConfig(
    val customApiKey: String = "",
    val customProviderPreset: String = "GEMINI_REST",
    val customModelName: String = "gemini-2.5-flash",
    val customEndpointUrl: String = "",
    val offlineModeForced: Boolean = false,
    val sleepModeActive: Boolean = false,
    val backgroundOverlayEnabled: Boolean = true,
    val overlayOpacityPercent: Int = 50,
    val ttsVoiceEnabled: Boolean = true,
    val silentMicFeedback: Boolean = true,
    val wakeWordEnabled: Boolean = true,
    val wakeWord: String = "ultron",
    val noiseGateLevel: Int = 45,
    val hologramTheme: String = "AMBER_CYAN",
    val rotationSpeed: Float = 1.0f,
    val alwaysOnLockscreen: Boolean = true,
    val airWaveWakeEnabled: Boolean = false,
    val motionSentryEnabled: Boolean = false
)

class UltronLocalStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val CUSTOM_API_KEY = stringPreferencesKey("custom_api_key")
        val CUSTOM_PROVIDER_PRESET = stringPreferencesKey("custom_provider_preset")
        val CUSTOM_MODEL_NAME = stringPreferencesKey("custom_model_name")
        val CUSTOM_ENDPOINT_URL = stringPreferencesKey("custom_endpoint_url")
        val OFFLINE_MODE_FORCED = booleanPreferencesKey("offline_mode_forced")
        val SLEEP_MODE_ACTIVE = booleanPreferencesKey("sleep_mode_active")
        val BACKGROUND_OVERLAY_ENABLED = booleanPreferencesKey("background_overlay_enabled")
        val OVERLAY_OPACITY_PERCENT = intPreferencesKey("overlay_opacity_percent")
        val TTS_VOICE_ENABLED = booleanPreferencesKey("tts_voice_enabled")
        val SILENT_MIC_FEEDBACK = booleanPreferencesKey("silent_mic_feedback")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val NOISE_GATE_LEVEL = intPreferencesKey("noise_gate_level")
        val HOLOGRAM_THEME = stringPreferencesKey("hologram_theme")
        val ROTATION_SPEED = floatPreferencesKey("rotation_speed")
        val ALWAYS_ON_LOCKSCREEN = booleanPreferencesKey("always_on_lockscreen")
        val AIR_WAVE_WAKE_ENABLED = booleanPreferencesKey("air_wave_wake_enabled")
        val MOTION_SENTRY_ENABLED = booleanPreferencesKey("motion_sentry_enabled")
    }

    val localConfigFlow: Flow<UltronLocalConfig> = appContext.ultronDataStore.data.map { prefs ->
        UltronLocalConfig(
            customApiKey = prefs[Keys.CUSTOM_API_KEY] ?: "",
            customProviderPreset = prefs[Keys.CUSTOM_PROVIDER_PRESET] ?: "GEMINI_REST",
            customModelName = prefs[Keys.CUSTOM_MODEL_NAME] ?: "gemini-2.5-flash",
            customEndpointUrl = prefs[Keys.CUSTOM_ENDPOINT_URL] ?: "",
            offlineModeForced = prefs[Keys.OFFLINE_MODE_FORCED] ?: false,
            sleepModeActive = prefs[Keys.SLEEP_MODE_ACTIVE] ?: false,
            backgroundOverlayEnabled = prefs[Keys.BACKGROUND_OVERLAY_ENABLED] ?: true,
            overlayOpacityPercent = (prefs[Keys.OVERLAY_OPACITY_PERCENT] ?: 50).coerceIn(10, 100),
            ttsVoiceEnabled = prefs[Keys.TTS_VOICE_ENABLED] ?: true,
            silentMicFeedback = prefs[Keys.SILENT_MIC_FEEDBACK] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            wakeWord = prefs[Keys.WAKE_WORD] ?: "ultron",
            noiseGateLevel = (prefs[Keys.NOISE_GATE_LEVEL] ?: 45).coerceIn(0, 100),
            hologramTheme = prefs[Keys.HOLOGRAM_THEME] ?: "AMBER_CYAN",
            rotationSpeed = (prefs[Keys.ROTATION_SPEED] ?: 1.0f).coerceIn(0.2f, 3.0f),
            alwaysOnLockscreen = prefs[Keys.ALWAYS_ON_LOCKSCREEN] ?: true,
            airWaveWakeEnabled = prefs[Keys.AIR_WAVE_WAKE_ENABLED] ?: false,
            motionSentryEnabled = prefs[Keys.MOTION_SENTRY_ENABLED] ?: false
        )
    }

    suspend fun saveCustomApiConfig(
        apiKey: String,
        preset: String,
        modelName: String,
        endpointUrl: String
    ) {
        appContext.ultronDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_API_KEY] = apiKey.trim()
            prefs[Keys.CUSTOM_PROVIDER_PRESET] = preset
            prefs[Keys.CUSTOM_MODEL_NAME] = modelName.trim()
            prefs[Keys.CUSTOM_ENDPOINT_URL] = endpointUrl.trim()
        }
    }

    suspend fun setOfflineModeForced(forced: Boolean) {
        appContext.ultronDataStore.edit { it[Keys.OFFLINE_MODE_FORCED] = forced }
    }

    suspend fun setSleepModeActive(sleeping: Boolean) {
        appContext.ultronDataStore.edit { it[Keys.SLEEP_MODE_ACTIVE] = sleeping }
    }

    suspend fun setBackgroundOverlayEnabled(enabled: Boolean) {
        appContext.ultronDataStore.edit { it[Keys.BACKGROUND_OVERLAY_ENABLED] = enabled }
    }

    suspend fun setTtsVoiceEnabled(enabled: Boolean) {
        appContext.ultronDataStore.edit { it[Keys.TTS_VOICE_ENABLED] = enabled }
    }

    suspend fun setAirWaveWakeEnabled(enabled: Boolean) {
        appContext.ultronDataStore.edit { it[Keys.AIR_WAVE_WAKE_ENABLED] = enabled }
    }

    suspend fun setMotionSentryEnabled(enabled: Boolean) {
        appContext.ultronDataStore.edit { it[Keys.MOTION_SENTRY_ENABLED] = enabled }
    }

    suspend fun mirrorRuntimeSettings(
        overlayOpacityPercent: Int,
        silentMicFeedback: Boolean,
        wakeWordEnabled: Boolean,
        wakeWord: String,
        noiseGateLevel: Int,
        hologramTheme: String,
        rotationSpeed: Float,
        alwaysOnLockscreen: Boolean
    ) {
        appContext.ultronDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_OPACITY_PERCENT] = overlayOpacityPercent.coerceIn(10, 100)
            prefs[Keys.SILENT_MIC_FEEDBACK] = silentMicFeedback
            prefs[Keys.WAKE_WORD_ENABLED] = wakeWordEnabled
            prefs[Keys.WAKE_WORD] = wakeWord.lowercase().ifBlank { "ultron" }
            prefs[Keys.NOISE_GATE_LEVEL] = noiseGateLevel.coerceIn(0, 100)
            prefs[Keys.HOLOGRAM_THEME] = hologramTheme
            prefs[Keys.ROTATION_SPEED] = rotationSpeed.coerceIn(0.2f, 3.0f)
            prefs[Keys.ALWAYS_ON_LOCKSCREEN] = alwaysOnLockscreen
        }
    }
}
