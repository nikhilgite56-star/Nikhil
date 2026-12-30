package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceLockSensitivity(val label: String, val threshold: Float) {
    RELAXED("Relaxed", 0.72f),
    BALANCED("Balanced", 0.80f),
    STRICT("Strict", 0.87f),
}

data class JarvisSettings(
    val backgroundServiceEnabled: Boolean = false,
    val showOnLockScreen: Boolean = true,
    val ttsEnabled: Boolean = true,
    val voiceLockEnabled: Boolean = false,
    val voiceLockSensitivity: VoiceLockSensitivity = VoiceLockSensitivity.BALANCED,
    val modelDownloadUrl: String = DEFAULT_MODEL_URL,
    val firstLaunchPromptDismissed: Boolean = false,
) {
    companion object {
        const val MODEL_FILENAME = "functiongemma-270m-it.litertlm"
        const val DEFAULT_MODEL_URL =
            "https://huggingface.co/litert-community/functiongemma-270m-ft-mobile-actions/resolve/main/mobile_actions_q8_ekv1024.litertlm"
    }
}

class JarvisPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<JarvisSettings> = _settings.asStateFlow()

    private fun load(): JarvisSettings {
        val rawSens = prefs.getString(KEY_VOICE_LOCK_SENSITIVITY, VoiceLockSensitivity.BALANCED.name)
        val sensitivity = VoiceLockSensitivity.entries.firstOrNull { it.name == rawSens }
            ?: VoiceLockSensitivity.BALANCED
        return JarvisSettings(
            backgroundServiceEnabled = prefs.getBoolean(KEY_BG_SERVICE, false),
            showOnLockScreen = prefs.getBoolean(KEY_LOCK_SCREEN, true),
            ttsEnabled = prefs.getBoolean(KEY_TTS_ENABLED, true),
            voiceLockEnabled = prefs.getBoolean(KEY_VOICE_LOCK_ENABLED, false),
            voiceLockSensitivity = sensitivity,
            modelDownloadUrl = prefs.getString(KEY_MODEL_URL, JarvisSettings.DEFAULT_MODEL_URL)
                ?.takeIf { it.isNotBlank() } ?: JarvisSettings.DEFAULT_MODEL_URL,
            firstLaunchPromptDismissed = prefs.getBoolean(KEY_PROMPT_DISMISSED, false),
        )
    }

    fun setBackgroundServiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BG_SERVICE, enabled).apply()
        _settings.value = _settings.value.copy(backgroundServiceEnabled = enabled)
    }

    fun setShowOnLockScreen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_SCREEN, enabled).apply()
        _settings.value = _settings.value.copy(showOnLockScreen = enabled)
    }

    fun setTtsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TTS_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(ttsEnabled = enabled)
    }

    fun setVoiceLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_LOCK_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(voiceLockEnabled = enabled)
    }

    fun setVoiceLockSensitivity(sensitivity: VoiceLockSensitivity) {
        prefs.edit().putString(KEY_VOICE_LOCK_SENSITIVITY, sensitivity.name).apply()
        _settings.value = _settings.value.copy(voiceLockSensitivity = sensitivity)
    }

    fun setModelDownloadUrl(url: String) {
        val cleaned = url.trim().ifBlank { JarvisSettings.DEFAULT_MODEL_URL }
        prefs.edit().putString(KEY_MODEL_URL, cleaned).apply()
        _settings.value = _settings.value.copy(modelDownloadUrl = cleaned)
    }

    fun setFirstLaunchPromptDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_PROMPT_DISMISSED, dismissed).apply()
        _settings.value = _settings.value.copy(firstLaunchPromptDismissed = dismissed)
    }

    companion object {
        private const val PREFS_NAME = "jarvis_offline_prefs"
        private const val KEY_BG_SERVICE = "bg_service_enabled"
        private const val KEY_LOCK_SCREEN = "show_on_lock_screen"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_VOICE_LOCK_ENABLED = "voice_lock_enabled"
        private const val KEY_VOICE_LOCK_SENSITIVITY = "voice_lock_sensitivity"
        private const val KEY_MODEL_URL = "model_download_url"
        private const val KEY_PROMPT_DISMISSED = "first_launch_prompt_dismissed"
    }
}
