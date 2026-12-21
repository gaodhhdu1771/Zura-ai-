package com.example.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AiProviderType
import com.example.core.model.AppThemeId
import com.example.core.model.CharacterId
import com.example.core.model.CustomPaletteOverride
import com.example.core.model.ElevenLabsModel
import com.example.core.model.GoogleTtsModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jaraDataStore: DataStore<Preferences> by preferencesDataStore(name = "jara_prefs")

data class JaraPrefsSnapshot(
    val activeCharacter: CharacterId = CharacterId.MAYA,
    val activeProvider: AiProviderType = AiProviderType.GEMINI_FIREBASE,
    val elevenLabsEnabled: Boolean = false,
    val useGoogleAiTts: Boolean = false,
    val femaleAssistantVoice: Boolean = true,
    val googleTtsModel: GoogleTtsModel = GoogleTtsModel.GEMINI_3_8_FLASH_TTS,
    val fastVoiceMode: Boolean = true,
    val elevenLabsModel: ElevenLabsModel = ElevenLabsModel.FLASH_V2_5,
    val activeTheme: AppThemeId = AppThemeId.CRYSTAL_GLASS,
    val darkModeOverride: String = "AUTO", // "AUTO", "DARK", "LIGHT"
    val autoTimeMoodTheme: Boolean = false,
    val lockScreenModeEnabled: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val autoSpeakReplies: Boolean = true,
    val silentBeepMute: Boolean = true,
    val customPalette: CustomPaletteOverride? = null
)

class JaraPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_CHARACTER = stringPreferencesKey("active_character")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val ELEVEN_ENABLED = booleanPreferencesKey("eleven_enabled")
        val USE_GOOGLE_AI_TTS = booleanPreferencesKey("use_google_ai_tts")
        val FEMALE_ASSISTANT_VOICE = booleanPreferencesKey("female_assistant_voice")
        val GOOGLE_TTS_MODEL = stringPreferencesKey("google_tts_model")
        val FAST_VOICE_MODE = booleanPreferencesKey("fast_voice_mode")
        val ELEVEN_MODEL = stringPreferencesKey("eleven_model")
        val ACTIVE_THEME = stringPreferencesKey("active_theme")
        val DARK_MODE = stringPreferencesKey("dark_mode_override")
        val AUTO_TIME_THEME = booleanPreferencesKey("auto_time_mood_theme")
        val LOCK_SCREEN_MODE = booleanPreferencesKey("lock_screen_mode")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_replies")
        val SILENT_BEEP_MUTE = booleanPreferencesKey("silent_beep_mute")

        // Custom AI-generated theme override
        val CUSTOM_THEME_NAME = stringPreferencesKey("custom_theme_name")
        val CUSTOM_PRIMARY = longPreferencesKey("custom_primary")
        val CUSTOM_SECONDARY = longPreferencesKey("custom_secondary")
        val CUSTOM_TERTIARY = longPreferencesKey("custom_tertiary")
        val CUSTOM_BG = longPreferencesKey("custom_bg")
        val CUSTOM_SURFACE = longPreferencesKey("custom_surface")
        val CUSTOM_IS_DARK = booleanPreferencesKey("custom_is_dark")
    }

    val snapshotFlow: Flow<JaraPrefsSnapshot> = context.jaraDataStore.data.map { prefs ->
        val customName = prefs[Keys.CUSTOM_THEME_NAME]
        val customPalette = if (!customName.isNullOrBlank()) {
            CustomPaletteOverride(
                name = customName,
                primaryHex = prefs[Keys.CUSTOM_PRIMARY] ?: 0xFF7CE8FF,
                secondaryHex = prefs[Keys.CUSTOM_SECONDARY] ?: 0xFFB088FF,
                tertiaryHex = prefs[Keys.CUSTOM_TERTIARY] ?: 0xFFFF9BD2,
                backgroundHex = prefs[Keys.CUSTOM_BG] ?: 0xFF070A16,
                surfaceHex = prefs[Keys.CUSTOM_SURFACE] ?: 0xFF10162B,
                isDark = prefs[Keys.CUSTOM_IS_DARK] ?: true
            )
        } else null

        JaraPrefsSnapshot(
            activeCharacter = CharacterId.fromId(prefs[Keys.ACTIVE_CHARACTER]),
            activeProvider = AiProviderType.entries.firstOrNull {
                it.name == prefs[Keys.ACTIVE_PROVIDER]
            } ?: AiProviderType.GEMINI_FIREBASE,
            elevenLabsEnabled = prefs[Keys.ELEVEN_ENABLED] ?: false,
            useGoogleAiTts = prefs[Keys.USE_GOOGLE_AI_TTS] ?: false,
            femaleAssistantVoice = prefs[Keys.FEMALE_ASSISTANT_VOICE] ?: true,
            googleTtsModel = GoogleTtsModel.entries.firstOrNull {
                it.modelId == prefs[Keys.GOOGLE_TTS_MODEL]
            } ?: GoogleTtsModel.GEMINI_3_8_FLASH_TTS,
            fastVoiceMode = prefs[Keys.FAST_VOICE_MODE] ?: true,
            elevenLabsModel = ElevenLabsModel.entries.firstOrNull {
                it.modelId == prefs[Keys.ELEVEN_MODEL]
            } ?: ElevenLabsModel.FLASH_V2_5,
            activeTheme = AppThemeId.entries.firstOrNull {
                it.name == prefs[Keys.ACTIVE_THEME]
            } ?: AppThemeId.CRYSTAL_GLASS,
            darkModeOverride = prefs[Keys.DARK_MODE] ?: "AUTO",
            autoTimeMoodTheme = prefs[Keys.AUTO_TIME_THEME] ?: false,
            lockScreenModeEnabled = prefs[Keys.LOCK_SCREEN_MODE] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            silentBeepMute = prefs[Keys.SILENT_BEEP_MUTE] ?: true,
            customPalette = customPalette
        )
    }

    suspend fun setActiveCharacter(id: CharacterId) {
        context.jaraDataStore.edit { it[Keys.ACTIVE_CHARACTER] = id.name }
    }

    suspend fun setActiveProvider(provider: AiProviderType) {
        context.jaraDataStore.edit { it[Keys.ACTIVE_PROVIDER] = provider.name }
    }

    suspend fun setElevenLabsEnabled(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.ELEVEN_ENABLED] = enabled }
    }

    suspend fun setUseGoogleAiTts(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.USE_GOOGLE_AI_TTS] = enabled }
    }

    suspend fun setFemaleAssistantVoice(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.FEMALE_ASSISTANT_VOICE] = enabled }
    }

    suspend fun setGoogleTtsModel(model: GoogleTtsModel) {
        context.jaraDataStore.edit { it[Keys.GOOGLE_TTS_MODEL] = model.modelId }
    }

    suspend fun setFastVoiceMode(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.FAST_VOICE_MODE] = enabled }
    }

    suspend fun setElevenLabsModel(model: ElevenLabsModel) {
        context.jaraDataStore.edit { it[Keys.ELEVEN_MODEL] = model.modelId }
    }

    suspend fun setTheme(theme: AppThemeId) {
        context.jaraDataStore.edit {
            it[Keys.ACTIVE_THEME] = theme.name
            it.remove(Keys.CUSTOM_THEME_NAME)
        }
    }

    suspend fun setCustomPalette(palette: CustomPaletteOverride) {
        context.jaraDataStore.edit {
            it[Keys.CUSTOM_THEME_NAME] = palette.name
            it[Keys.CUSTOM_PRIMARY] = palette.primaryHex
            it[Keys.CUSTOM_SECONDARY] = palette.secondaryHex
            it[Keys.CUSTOM_TERTIARY] = palette.tertiaryHex
            it[Keys.CUSTOM_BG] = palette.backgroundHex
            it[Keys.CUSTOM_SURFACE] = palette.surfaceHex
            it[Keys.CUSTOM_IS_DARK] = palette.isDark
        }
    }

    suspend fun setDarkModeOverride(mode: String) {
        context.jaraDataStore.edit { it[Keys.DARK_MODE] = mode }
    }

    suspend fun setAutoTimeMoodTheme(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.AUTO_TIME_THEME] = enabled }
    }

    suspend fun setLockScreenMode(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.LOCK_SCREEN_MODE] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setAutoSpeakReplies(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setSilentBeepMute(enabled: Boolean) {
        context.jaraDataStore.edit { it[Keys.SILENT_BEEP_MUTE] = enabled }
    }
}
