package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.supramaniDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "supramani_preferences",
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val BACKGROUND_ASSISTANT_ENABLED = booleanPreferencesKey("background_assistant_enabled")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_SENSITIVITY = floatPreferencesKey("wake_sensitivity")
        val LISTENING_TIMEOUT_SECONDS = intPreferencesKey("listening_timeout_seconds")
        val AUTO_RESUME_LISTENING = booleanPreferencesKey("auto_resume_listening")
        val PREFER_OFFLINE_WAKE = booleanPreferencesKey("prefer_offline_wake")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val SPEAK_RESPONSES = booleanPreferencesKey("speak_responses")
        val ACTIVATION_CHIME = booleanPreferencesKey("activation_chime")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SAVE_HISTORY_LOCALLY = booleanPreferencesKey("save_history_locally")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val TEST_STATUS_MAP = stringPreferencesKey("device_test_statuses")
        val LAST_ACTIVATION_MS = longPreferencesKey("last_activation_ms")
        val LAST_INTERRUPTION_MS = longPreferencesKey("last_interruption_ms")
        val LAST_INTERRUPTION_REASON = stringPreferencesKey("last_interruption_reason")
        val SERVICE_RESTART_COUNT = intPreferencesKey("service_restart_count")
    }

    val preferencesFlow: Flow<AssistantPreferences> = context.supramaniDataStore.data.map { prefs ->
        val langName = prefs[Keys.VOICE_LANGUAGE] ?: VoiceLanguage.TANGLISH.name
        val language = runCatching { VoiceLanguage.valueOf(langName) }.getOrDefault(VoiceLanguage.TANGLISH)
        AssistantPreferences(
            backgroundAssistantEnabled = prefs[Keys.BACKGROUND_ASSISTANT_ENABLED] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeSensitivity = (prefs[Keys.WAKE_SENSITIVITY] ?: 0.6f).coerceIn(0.2f, 1.0f),
            listeningTimeoutSeconds = (prefs[Keys.LISTENING_TIMEOUT_SECONDS] ?: 10).coerceIn(6, 25),
            autoResumeListening = prefs[Keys.AUTO_RESUME_LISTENING] ?: true,
            preferOfflineWakeEngine = prefs[Keys.PREFER_OFFLINE_WAKE] ?: true,
            voiceLanguage = language,
            speakResponses = prefs[Keys.SPEAK_RESPONSES] ?: true,
            activationChime = prefs[Keys.ACTIVATION_CHIME] ?: true,
            keepScreenOnWhileOpen = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            saveHistoryLocally = prefs[Keys.SAVE_HISTORY_LOCALLY] ?: true,
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.75f, 1.4f),
        )
    }

    val healthTelemetryFlow: Flow<Triple<Long, Long, Pair<String, Int>>> = context.supramaniDataStore.data.map { prefs ->
        Triple(
            prefs[Keys.LAST_ACTIVATION_MS] ?: 0L,
            prefs[Keys.LAST_INTERRUPTION_MS] ?: 0L,
            (prefs[Keys.LAST_INTERRUPTION_REASON] ?: "None recorded") to (prefs[Keys.SERVICE_RESTART_COUNT] ?: 0),
        )
    }

    val deviceTestStatusesFlow: Flow<Map<Int, DeviceTestStatus>> = context.supramaniDataStore.data.map { prefs ->
        val raw = prefs[Keys.TEST_STATUS_MAP].orEmpty()
        if (raw.isBlank()) return@map emptyMap()
        raw.split(";")
            .mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size != 2) return@mapNotNull null
                val id = parts[0].toIntOrNull() ?: return@mapNotNull null
                val status = runCatching { DeviceTestStatus.valueOf(parts[1]) }.getOrNull() ?: return@mapNotNull null
                id to status
            }
            .toMap()
    }

    suspend fun setBackgroundAssistantEnabled(enabled: Boolean) {
        context.supramaniDataStore.edit { it[Keys.BACKGROUND_ASSISTANT_ENABLED] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.supramaniDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setWakeSensitivity(sensitivity: Float) {
        context.supramaniDataStore.edit { it[Keys.WAKE_SENSITIVITY] = sensitivity.coerceIn(0.2f, 1.0f) }
    }

    suspend fun setListeningTimeoutSeconds(seconds: Int) {
        context.supramaniDataStore.edit { it[Keys.LISTENING_TIMEOUT_SECONDS] = seconds.coerceIn(6, 25) }
    }

    suspend fun setAutoResumeListening(enabled: Boolean) {
        context.supramaniDataStore.edit { it[Keys.AUTO_RESUME_LISTENING] = enabled }
    }

    suspend fun setPreferOfflineWakeEngine(enabled: Boolean) {
        context.supramaniDataStore.edit { it[Keys.PREFER_OFFLINE_WAKE] = enabled }
    }

    suspend fun setVoiceLanguage(language: VoiceLanguage) {
        context.supramaniDataStore.edit { it[Keys.VOICE_LANGUAGE] = language.name }
    }

    suspend fun setSpeakResponses(enabled: Boolean) {
        context.supramaniDataStore.edit { it[Keys.SPEAK_RESPONSES] = enabled }
    }

    suspend fun setActivationChime(enabled: Boolean) {
        context.supramaniDataStore.edit { it[Keys.ACTIVATION_CHIME] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.supramaniDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setSaveHistoryLocally(enabled: Boolean) {
        context.supramaniDataStore.edit { it[Keys.SAVE_HISTORY_LOCALLY] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.supramaniDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.75f, 1.4f) }
    }

    suspend fun recordActivation(timestampMs: Long = System.currentTimeMillis()) {
        context.supramaniDataStore.edit { it[Keys.LAST_ACTIVATION_MS] = timestampMs }
    }

    suspend fun recordInterruption(reason: String, timestampMs: Long = System.currentTimeMillis()) {
        context.supramaniDataStore.edit {
            it[Keys.LAST_INTERRUPTION_MS] = timestampMs
            it[Keys.LAST_INTERRUPTION_REASON] = reason
        }
    }

    suspend fun incrementServiceRestartCount() {
        context.supramaniDataStore.edit {
            val current = it[Keys.SERVICE_RESTART_COUNT] ?: 0
            it[Keys.SERVICE_RESTART_COUNT] = current + 1
        }
    }

    suspend fun setDeviceTestStatus(testId: Int, status: DeviceTestStatus) {
        context.supramaniDataStore.edit { prefs ->
            val current = prefs[Keys.TEST_STATUS_MAP].orEmpty()
                .split(";")
                .filter { it.contains(":") }
                .associate {
                    val (k, v) = it.split(":", limit = 2)
                    k to v
                }
                .toMutableMap()
            current[testId.toString()] = status.name
            prefs[Keys.TEST_STATUS_MAP] = current.entries.joinToString(";") { "${it.key}:${it.value}" }
        }
    }
}
