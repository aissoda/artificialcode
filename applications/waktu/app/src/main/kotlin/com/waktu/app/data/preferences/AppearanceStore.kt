package com.waktu.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class AppTheme(
    val storageKey: String,
    val label: String,
) {
    SAGE("sage", "Sage"),
    SKY("sky", "Sky"),
    LAVENDER("lavender", "Lavender"),
    SAKURA("sakura", "Sakura"),
    PEACH("peach", "Peach"),
    LAGOON("lagoon", "Lagoon"),
    SAND("sand", "Sand"),
    MOONLIGHT("moonlight", "Moonlight"),
    ;

    companion object {
        val default: AppTheme = SAGE

        fun fromStored(raw: String?): AppTheme =
            entries.firstOrNull { it.storageKey == raw } ?: default
    }
}

enum class DisplayMode(val storageKey: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fromStored(key: String?) = entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

private val Context.appearanceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "appearance_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface AppearanceStore {
    val expanded: Flow<Boolean>
    suspend fun setExpanded(expanded: Boolean)
    val mode: Flow<DisplayMode>
    suspend fun setMode(mode: DisplayMode)
    val theme: Flow<AppTheme>

    suspend fun current(): AppTheme

    suspend fun set(theme: AppTheme)
}

class DataStoreAppearanceStore(
    private val store: DataStore<Preferences>,
) : AppearanceStore {
    constructor(context: Context) : this(context.appearanceDataStore)

    private val preferences: Flow<Preferences> = store.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    override val theme: Flow<AppTheme> = preferences
        .map { prefs -> AppTheme.fromStored(prefs[KEY_THEME]) }

    override val mode = preferences.map { DisplayMode.fromStored(it[KEY_MODE]) }
    override val expanded = preferences.map { it[KEY_EXPANDED] ?: false }

    override suspend fun setExpanded(expanded: Boolean) {
        store.edit { it[KEY_EXPANDED] = expanded }
    }

    override suspend fun setMode(mode: DisplayMode) {
        store.edit { it[KEY_MODE] = mode.storageKey }
    }

    override suspend fun current(): AppTheme = theme.first()

    override suspend fun set(theme: AppTheme) {
        store.edit { prefs ->
            prefs[KEY_THEME] = theme.storageKey
        }
    }

    private companion object {
        val KEY_EXPANDED = booleanPreferencesKey("expanded_timetable")
        val KEY_MODE = stringPreferencesKey("display_mode")
        val KEY_THEME = stringPreferencesKey("theme_name")
    }
}
