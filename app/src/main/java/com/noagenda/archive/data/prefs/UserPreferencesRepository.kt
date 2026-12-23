package com.noagenda.archive.data.prefs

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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "no_agenda_prefs")

enum class AutoAdvanceMode(val label: String, val subtitle: String) {
    QUEUE_ONLY("Queue Only", "Play queued episodes, then stop"),
    CHRONOLOGICAL_NEXT("Binge Forward", "Auto-play next episode number (1 → 2 → 3)"),
    NEWEST_NEXT("Archive Reverse", "Auto-play older episode next (1916 → 1915)")
}

enum class AppThemeMode(val label: String) {
    DARK("Midnight Broadcast"),
    LIGHT("Daylight"),
    SYSTEM("Follow System")
}

data class UserPreferences(
    val rememberPosition: Boolean = true,
    val restoreLastEpisodeOnLaunch: Boolean = true,
    val autoPlayOnLaunch: Boolean = false,
    val smartRewindSeconds: Int = 2,
    val lastEpisodeCode: String? = null,
    val lastPositionMs: Long = 0L,
    val lastPausedAtMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val skipBackSeconds: Int = 15,
    val skipForwardSeconds: Int = 30,
    val skipSilence: Boolean = false,
    val volumeBoost: Boolean = false,
    val autoAdvanceMode: AutoAdvanceMode = AutoAdvanceMode.CHRONOLOGICAL_NEXT,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val lastArchiveSyncAt: Long = 0L
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val REMEMBER_POSITION = booleanPreferencesKey("remember_position")
        val RESTORE_ON_LAUNCH = booleanPreferencesKey("restore_on_launch")
        val AUTO_PLAY_ON_LAUNCH = booleanPreferencesKey("auto_play_on_launch")
        val SMART_REWIND_SEC = intPreferencesKey("smart_rewind_sec")
        val LAST_EPISODE_CODE = stringPreferencesKey("last_episode_code")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val LAST_PAUSED_AT_MS = longPreferencesKey("last_paused_at_ms")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val SKIP_BACK_SEC = intPreferencesKey("skip_back_sec")
        val SKIP_FORWARD_SEC = intPreferencesKey("skip_forward_sec")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val VOLUME_BOOST = booleanPreferencesKey("volume_boost")
        val AUTO_ADVANCE = stringPreferencesKey("auto_advance")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_ARCHIVE_SYNC = longPreferencesKey("last_archive_sync")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            rememberPosition = prefs[Keys.REMEMBER_POSITION] ?: true,
            restoreLastEpisodeOnLaunch = prefs[Keys.RESTORE_ON_LAUNCH] ?: true,
            autoPlayOnLaunch = prefs[Keys.AUTO_PLAY_ON_LAUNCH] ?: false,
            smartRewindSeconds = prefs[Keys.SMART_REWIND_SEC] ?: 2,
            lastEpisodeCode = prefs[Keys.LAST_EPISODE_CODE],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            lastPausedAtMs = prefs[Keys.LAST_PAUSED_AT_MS] ?: 0L,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            skipBackSeconds = prefs[Keys.SKIP_BACK_SEC] ?: 15,
            skipForwardSeconds = prefs[Keys.SKIP_FORWARD_SEC] ?: 30,
            skipSilence = prefs[Keys.SKIP_SILENCE] ?: false,
            volumeBoost = prefs[Keys.VOLUME_BOOST] ?: false,
            autoAdvanceMode = prefs[Keys.AUTO_ADVANCE]?.let {
                runCatching { AutoAdvanceMode.valueOf(it) }.getOrNull()
            } ?: AutoAdvanceMode.CHRONOLOGICAL_NEXT,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.DARK,
            lastArchiveSyncAt = prefs[Keys.LAST_ARCHIVE_SYNC] ?: 0L
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun saveLastPlayback(episodeCode: String, positionMs: Long, pausedAtMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_EPISODE_CODE] = episodeCode
            prefs[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
            prefs[Keys.LAST_PAUSED_AT_MS] = pausedAtMs
        }
    }

    suspend fun setRememberPosition(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REMEMBER_POSITION] = enabled }
    }

    suspend fun setRestoreOnLaunch(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RESTORE_ON_LAUNCH] = enabled }
    }

    suspend fun setAutoPlayOnLaunch(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PLAY_ON_LAUNCH] = enabled }
    }

    suspend fun setSmartRewindSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.SMART_REWIND_SEC] = seconds }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed }
    }

    suspend fun setSkipBackSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.SKIP_BACK_SEC] = seconds }
    }

    suspend fun setSkipForwardSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.SKIP_FORWARD_SEC] = seconds }
    }

    suspend fun setSkipSilence(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SKIP_SILENCE] = enabled }
    }

    suspend fun setVolumeBoost(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOLUME_BOOST] = enabled }
    }

    suspend fun setAutoAdvanceMode(mode: AutoAdvanceMode) {
        context.dataStore.edit { it[Keys.AUTO_ADVANCE] = mode.name }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLastArchiveSyncAt(epochMs: Long) {
        context.dataStore.edit { it[Keys.LAST_ARCHIVE_SYNC] = epochMs }
    }
}
