package com.wxkzd.yuanlu.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wxkzd.yuanlu.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings_prefs")

/** 精听页工具行三开关持久化偏好（对齐小程序 PREF_KEYS：逐词开 / 跟随开 / 译文关） */
data class IntensiveToolbarPrefs(
    val wordSweep: Boolean = true,
    val autoScroll: Boolean = true,
    val showTranslation: Boolean = false
)

/** 应用偏好（主题、精听工具栏等），与登录态的 auth_prefs 分离 */
@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val THEME_KEY = intPreferencesKey("theme_mode")
    private val IGNORED_UPDATE_VERSION_CODE_KEY = intPreferencesKey("ignored_update_version_code")
    private val INTENSIVE_WORD_SWEEP_KEY = booleanPreferencesKey("intensive_word_sweep")
    private val INTENSIVE_AUTO_SCROLL_KEY = booleanPreferencesKey("intensive_auto_scroll")
    private val INTENSIVE_SHOW_TRANSLATION_KEY = booleanPreferencesKey("intensive_show_translation")

    val themeModeFlow: Flow<ThemeMode> = context.settingsDataStore.data.map { preferences ->
        when (preferences[THEME_KEY]) {
            1 -> ThemeMode.LIGHT
            2 -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    val ignoredUpdateVersionCodeFlow: Flow<Int> = context.settingsDataStore.data.map { preferences ->
        preferences[IGNORED_UPDATE_VERSION_CODE_KEY] ?: 0
    }

    val intensiveToolbarPrefsFlow: Flow<IntensiveToolbarPrefs> = context.settingsDataStore.data.map { preferences ->
        IntensiveToolbarPrefs(
            wordSweep = preferences[INTENSIVE_WORD_SWEEP_KEY] ?: true,
            autoScroll = preferences[INTENSIVE_AUTO_SCROLL_KEY] ?: true,
            showTranslation = preferences[INTENSIVE_SHOW_TRANSLATION_KEY] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { preferences ->
            preferences[THEME_KEY] = when (mode) {
                ThemeMode.SYSTEM -> 0
                ThemeMode.LIGHT -> 1
                ThemeMode.DARK -> 2
            }
        }
    }

    suspend fun setIgnoredUpdateVersionCode(versionCode: Int) {
        context.settingsDataStore.edit { preferences ->
            preferences[IGNORED_UPDATE_VERSION_CODE_KEY] = versionCode
        }
    }

    suspend fun setIntensiveWordSweep(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[INTENSIVE_WORD_SWEEP_KEY] = enabled
        }
    }

    suspend fun setIntensiveAutoScroll(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[INTENSIVE_AUTO_SCROLL_KEY] = enabled
        }
    }

    suspend fun setIntensiveShowTranslation(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[INTENSIVE_SHOW_TRANSLATION_KEY] = enabled
        }
    }
}
