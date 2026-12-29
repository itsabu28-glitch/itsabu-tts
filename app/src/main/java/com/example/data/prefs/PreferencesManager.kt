package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.models.TinyAsrCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sadoDataStore: DataStore<Preferences> by preferencesDataStore(name = "sado_prefs")

enum class BubbleSize(val dp: Int) {
    SMALL(48),
    MEDIUM(58),
    LARGE(68),
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class UiLanguage(val tag: String, val label: String) {
    UZ("uz", "O'zbekcha"),
    EN("en", "English"),
    RU("ru", "Русский"),
}

enum class ScriptConversionMode {
    NONE,
    TO_LATIN,
    TO_CYRILLIC,
}

data class UserSettings(
    val activeLanguageCode: String = "uz",
    val bubbleEnabled: Boolean = true,
    val bubbleSize: BubbleSize = BubbleSize.MEDIUM,
    val bubblePosX: Int = -1,
    val bubblePosY: Int = 360,
    val bubbleTutorialShown: Boolean = false,
    val autoPunctuation: Boolean = true,
    val autoCapitalization: Boolean = true,
    val voiceCommandsEnabled: Boolean = true,
    val scriptConversionMode: ScriptConversionMode = ScriptConversionMode.NONE,
    val silenceTimeoutSec: Int = 2,
    val hapticFeedback: Boolean = true,
    val historyEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val uiLanguage: UiLanguage = UiLanguage.UZ,
    val onboardingCompleted: Boolean = false,
    val draftTranscript: String = "",
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val ACTIVE_LANG = stringPreferencesKey("active_language_code")
        val BUBBLE_ENABLED = booleanPreferencesKey("bubble_enabled")
        val BUBBLE_SIZE = stringPreferencesKey("bubble_size")
        val BUBBLE_POS_X = intPreferencesKey("bubble_pos_x")
        val BUBBLE_POS_Y = intPreferencesKey("bubble_pos_y")
        val BUBBLE_TUTORIAL_SHOWN = booleanPreferencesKey("bubble_tutorial_shown")
        val AUTO_PUNCTUATION = booleanPreferencesKey("auto_punctuation")
        val AUTO_CAPITALIZATION = booleanPreferencesKey("auto_capitalization")
        val VOICE_COMMANDS = booleanPreferencesKey("voice_commands_enabled")
        val SCRIPT_MODE = stringPreferencesKey("script_conversion_mode")
        val SILENCE_TIMEOUT = intPreferencesKey("silence_timeout_sec")
        val HAPTIC = booleanPreferencesKey("haptic_feedback")
        val HISTORY_ENABLED = booleanPreferencesKey("history_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val UI_LANGUAGE = stringPreferencesKey("ui_language")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DRAFT_TRANSCRIPT = stringPreferencesKey("draft_transcript")
    }

    val settings: Flow<UserSettings> = context.sadoDataStore.data.map { prefs ->
        UserSettings(
            activeLanguageCode = prefs[Keys.ACTIVE_LANG]?.let { stored ->
                TinyAsrCatalog.findByCode(stored)?.code ?: stored
            } ?: "uz",
            bubbleEnabled = prefs[Keys.BUBBLE_ENABLED] ?: true,
            bubbleSize = runCatching {
                BubbleSize.valueOf(prefs[Keys.BUBBLE_SIZE] ?: BubbleSize.MEDIUM.name)
            }.getOrDefault(BubbleSize.MEDIUM),
            bubblePosX = prefs[Keys.BUBBLE_POS_X] ?: -1,
            bubblePosY = prefs[Keys.BUBBLE_POS_Y] ?: 360,
            bubbleTutorialShown = prefs[Keys.BUBBLE_TUTORIAL_SHOWN] ?: false,
            autoPunctuation = prefs[Keys.AUTO_PUNCTUATION] ?: true,
            autoCapitalization = prefs[Keys.AUTO_CAPITALIZATION] ?: true,
            voiceCommandsEnabled = prefs[Keys.VOICE_COMMANDS] ?: true,
            scriptConversionMode = runCatching {
                ScriptConversionMode.valueOf(prefs[Keys.SCRIPT_MODE] ?: ScriptConversionMode.NONE.name)
            }.getOrDefault(ScriptConversionMode.NONE),
            silenceTimeoutSec = (prefs[Keys.SILENCE_TIMEOUT] ?: 2).coerceIn(1, 5),
            hapticFeedback = prefs[Keys.HAPTIC] ?: true,
            historyEnabled = prefs[Keys.HISTORY_ENABLED] ?: true,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            uiLanguage = runCatching {
                UiLanguage.valueOf(prefs[Keys.UI_LANGUAGE] ?: UiLanguage.UZ.name)
            }.getOrDefault(UiLanguage.UZ),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            draftTranscript = prefs[Keys.DRAFT_TRANSCRIPT] ?: "",
        )
    }

    suspend fun setActiveLanguage(code: String) {
        context.sadoDataStore.edit { it[Keys.ACTIVE_LANG] = code }
    }

    suspend fun setBubbleEnabled(enabled: Boolean) {
        context.sadoDataStore.edit { it[Keys.BUBBLE_ENABLED] = enabled }
    }

    suspend fun setBubbleSize(size: BubbleSize) {
        context.sadoDataStore.edit { it[Keys.BUBBLE_SIZE] = size.name }
    }

    suspend fun setBubblePosition(x: Int, y: Int) {
        context.sadoDataStore.edit {
            it[Keys.BUBBLE_POS_X] = x
            it[Keys.BUBBLE_POS_Y] = y
        }
    }

    suspend fun setBubbleTutorialShown(shown: Boolean) {
        context.sadoDataStore.edit { it[Keys.BUBBLE_TUTORIAL_SHOWN] = shown }
    }

    suspend fun setAutoPunctuation(enabled: Boolean) {
        context.sadoDataStore.edit { it[Keys.AUTO_PUNCTUATION] = enabled }
    }

    suspend fun setAutoCapitalization(enabled: Boolean) {
        context.sadoDataStore.edit { it[Keys.AUTO_CAPITALIZATION] = enabled }
    }

    suspend fun setVoiceCommandsEnabled(enabled: Boolean) {
        context.sadoDataStore.edit { it[Keys.VOICE_COMMANDS] = enabled }
    }

    suspend fun setScriptConversionMode(mode: ScriptConversionMode) {
        context.sadoDataStore.edit { it[Keys.SCRIPT_MODE] = mode.name }
    }

    suspend fun setSilenceTimeoutSec(seconds: Int) {
        context.sadoDataStore.edit { it[Keys.SILENCE_TIMEOUT] = seconds.coerceIn(1, 5) }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.sadoDataStore.edit { it[Keys.HAPTIC] = enabled }
    }

    suspend fun setHistoryEnabled(enabled: Boolean) {
        context.sadoDataStore.edit { it[Keys.HISTORY_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sadoDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUiLanguage(language: UiLanguage) {
        context.sadoDataStore.edit { it[Keys.UI_LANGUAGE] = language.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.sadoDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun saveDraftTranscript(text: String) {
        context.sadoDataStore.edit { it[Keys.DRAFT_TRANSCRIPT] = text }
    }
}
