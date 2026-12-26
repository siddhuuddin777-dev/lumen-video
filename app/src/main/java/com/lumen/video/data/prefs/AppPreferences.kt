package com.lumen.video.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class UserSettings(
    val tmdbApiKey: String = "",
    val hindiDubbedPriority: Boolean = true,
    val filter4kOnMobileData: Boolean = true,
    val nightDialogueBoost: Boolean = false,
    val autoPauseBluetoothDisconnect: Boolean = true,
    val backgroundAudioEnabled: Boolean = false,
    val autoPlayNextEpisode: Boolean = true,
    val defaultDecoderMode: String = "AUTO", // AUTO, HW, SW
    val subtitleFontSizeSp: Float = 18f,
    val subtitleBottomOffsetDp: Float = 40f,
    val subtitleEdgeOutline: Boolean = true,
    val rotationLocked: Boolean = false
)

@Singleton
class AppPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val TMDB_API_KEY = stringPreferencesKey("tmdb_api_key")
        val HINDI_PRIORITY = booleanPreferencesKey("hindi_dubbed_priority")
        val FILTER_4K_MOBILE = booleanPreferencesKey("filter_4k_mobile_data")
        val NIGHT_DIALOGUE_BOOST = booleanPreferencesKey("night_dialogue_boost")
        val AUTO_PAUSE_BT = booleanPreferencesKey("auto_pause_bt_disconnect")
        val BG_AUDIO = booleanPreferencesKey("background_audio_enabled")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next_episode")
        val DEFAULT_DECODER = stringPreferencesKey("default_decoder_mode")
        val SUB_FONT_SIZE = floatPreferencesKey("subtitle_font_size_sp")
        val SUB_BOTTOM_OFFSET = floatPreferencesKey("subtitle_bottom_offset_dp")
        val SUB_EDGE_OUTLINE = booleanPreferencesKey("subtitle_edge_outline")
        val ROTATION_LOCKED = booleanPreferencesKey("rotation_locked")
    }

    val settingsFlow: Flow<UserSettings> = dataStore.data.map { prefs ->
        UserSettings(
            tmdbApiKey = prefs[Keys.TMDB_API_KEY].orEmpty(),
            hindiDubbedPriority = prefs[Keys.HINDI_PRIORITY] ?: true,
            filter4kOnMobileData = prefs[Keys.FILTER_4K_MOBILE] ?: true,
            nightDialogueBoost = prefs[Keys.NIGHT_DIALOGUE_BOOST] ?: false,
            autoPauseBluetoothDisconnect = prefs[Keys.AUTO_PAUSE_BT] ?: true,
            backgroundAudioEnabled = prefs[Keys.BG_AUDIO] ?: false,
            autoPlayNextEpisode = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            defaultDecoderMode = prefs[Keys.DEFAULT_DECODER] ?: "AUTO",
            subtitleFontSizeSp = prefs[Keys.SUB_FONT_SIZE] ?: 18f,
            subtitleBottomOffsetDp = prefs[Keys.SUB_BOTTOM_OFFSET] ?: 40f,
            subtitleEdgeOutline = prefs[Keys.SUB_EDGE_OUTLINE] ?: true,
            rotationLocked = prefs[Keys.ROTATION_LOCKED] ?: false
        )
    }

    suspend fun setTmdbApiKey(key: String) {
        dataStore.edit { it[Keys.TMDB_API_KEY] = key.trim() }
    }

    suspend fun setHindiPriority(enabled: Boolean) {
        dataStore.edit { it[Keys.HINDI_PRIORITY] = enabled }
    }

    suspend fun setFilter4kOnMobileData(enabled: Boolean) {
        dataStore.edit { it[Keys.FILTER_4K_MOBILE] = enabled }
    }

    suspend fun setNightDialogueBoost(enabled: Boolean) {
        dataStore.edit { it[Keys.NIGHT_DIALOGUE_BOOST] = enabled }
    }

    suspend fun setAutoPauseBluetoothDisconnect(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_PAUSE_BT] = enabled }
    }

    suspend fun setBackgroundAudioEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BG_AUDIO] = enabled }
    }

    suspend fun setAutoPlayNextEpisode(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun setDefaultDecoderMode(mode: String) {
        dataStore.edit { it[Keys.DEFAULT_DECODER] = mode }
    }

    suspend fun setSubtitleFontSize(sizeSp: Float) {
        dataStore.edit { it[Keys.SUB_FONT_SIZE] = sizeSp.coerceIn(12f, 34f) }
    }

    suspend fun setSubtitleBottomOffset(offsetDp: Float) {
        dataStore.edit { it[Keys.SUB_BOTTOM_OFFSET] = offsetDp.coerceIn(12f, 180f) }
    }

    suspend fun setSubtitleEdgeOutline(enabled: Boolean) {
        dataStore.edit { it[Keys.SUB_EDGE_OUTLINE] = enabled }
    }

    suspend fun setRotationLocked(locked: Boolean) {
        dataStore.edit { it[Keys.ROTATION_LOCKED] = locked }
    }
}
