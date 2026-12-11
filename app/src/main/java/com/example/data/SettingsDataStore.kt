package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.waviorSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wavior_preferences"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DECODER = stringPreferencesKey("decoder_preference")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val SEEK_INTERVAL = intPreferencesKey("seek_interval_seconds")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEMO_CATALOG = booleanPreferencesKey("demo_catalog_enabled")
        val DEFAULT_VIDEOS_FOLDER_VIEW = booleanPreferencesKey("default_videos_folder_view")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset_name")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
    }

    val settingsFlow: Flow<UserSettings> = context.waviorSettingsDataStore.data.map { prefs ->
        UserSettings(
            decoderPreference = prefs[Keys.DECODER]?.let {
                runCatching { DecoderPreference.valueOf(it) }.getOrNull()
            } ?: DecoderPreference.AUTO_FALLBACK,
            resumePlayback = prefs[Keys.RESUME_PLAYBACK] ?: true,
            seekIntervalSeconds = prefs[Keys.SEEK_INTERVAL] ?: 10,
            autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.AMOLED,
            demoCatalogEnabled = prefs[Keys.DEMO_CATALOG] ?: true,
            defaultVideosFolderView = prefs[Keys.DEFAULT_VIDEOS_FOLDER_VIEW] ?: true,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPresetName = prefs[Keys.EQ_PRESET] ?: "Flat",
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 0
        )
    }

    suspend fun setDecoderPreference(preference: DecoderPreference) {
        context.waviorSettingsDataStore.edit { it[Keys.DECODER] = preference.name }
    }

    suspend fun setResumePlayback(enabled: Boolean) {
        context.waviorSettingsDataStore.edit { it[Keys.RESUME_PLAYBACK] = enabled }
    }

    suspend fun setSeekInterval(seconds: Int) {
        context.waviorSettingsDataStore.edit { it[Keys.SEEK_INTERVAL] = seconds }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.waviorSettingsDataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.waviorSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDemoCatalogEnabled(enabled: Boolean) {
        context.waviorSettingsDataStore.edit { it[Keys.DEMO_CATALOG] = enabled }
    }

    suspend fun setDefaultVideosFolderView(enabled: Boolean) {
        context.waviorSettingsDataStore.edit { it[Keys.DEFAULT_VIDEOS_FOLDER_VIEW] = enabled }
    }

    suspend fun setEqSettings(enabled: Boolean, presetName: String, bassStrength: Int) {
        context.waviorSettingsDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET] = presetName
            it[Keys.BASS_BOOST] = bassStrength
        }
    }
}
