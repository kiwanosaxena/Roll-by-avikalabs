package com.avikalabs.roll.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode {
    SYSTEM,
    DAY,
    NIGHT
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "roll_settings")

class RollPreferences(private val context: Context) {

    private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    private val KEY_HOME_DOUBLE_TAP_ENABLED = booleanPreferencesKey("home_double_tap_enabled")

    val themeModeFlow: Flow<ThemeMode> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.name
        try {
            ThemeMode.valueOf(raw)
        } catch (_: Exception) {
            ThemeMode.SYSTEM
        }
    }

    val homeDoubleTapEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_HOME_DOUBLE_TAP_ENABLED] ?: false
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { preferences ->
            preferences[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun setHomeDoubleTapEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_HOME_DOUBLE_TAP_ENABLED] = enabled
        }
    }

    private val KEY_FINISHED_TIP_SETS = androidx.datastore.preferences.core.stringSetPreferencesKey("finished_tip_sets")
    private val KEY_TUTORIALS_DISABLED = booleanPreferencesKey("tutorials_disabled")

    val finishedTipSetsFlow: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[KEY_FINISHED_TIP_SETS] ?: emptySet()
    }

    val tutorialsDisabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_TUTORIALS_DISABLED] ?: false
    }

    suspend fun markTipSetFinished(tipSetId: String) {
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_FINISHED_TIP_SETS] ?: emptySet()
            preferences[KEY_FINISHED_TIP_SETS] = current + tipSetId
        }
    }

    suspend fun setTutorialsDisabled(disabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_TUTORIALS_DISABLED] = disabled
        }
    }

    suspend fun resetTutorials() {
        context.dataStore.edit { preferences ->
            preferences[KEY_FINISHED_TIP_SETS] = emptySet()
            preferences[KEY_TUTORIALS_DISABLED] = false
        }
    }

    fun isTutorialDisabledSync(): Boolean {
        return try {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                context.dataStore.data.first()[KEY_TUTORIALS_DISABLED] ?: false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun getFinishedTipSetsSync(): Set<String> {
        return try {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                context.dataStore.data.first()[KEY_FINISHED_TIP_SETS] ?: emptySet()
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    suspend fun isHomeDoubleTapEnabledSync(): Boolean {
        return try {
            context.dataStore.data.first()[KEY_HOME_DOUBLE_TAP_ENABLED] ?: false
        } catch (_: Exception) {
            false
        }
    }
}
