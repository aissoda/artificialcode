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
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.waktuDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "waktu_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface ZoneSelectionStore {
    val selectedZone: Flow<PrayerZone>

    /** True only after the user explicitly picked a zone; default WLY01 is not explicit. */
    val hasExplicitSelection: Flow<Boolean>

    suspend fun current(): PrayerZone

    suspend fun isExplicitlySelected(): Boolean

    suspend fun set(zoneCode: String)
}

data class LegacyZoneSelection(
    val zoneCode: String?,
    val explicit: Boolean,
    val placesMigrated: Boolean,
)

class SelectedZoneStore(
    private val context: Context,
) : ZoneSelectionStore {
    private val preferences: Flow<Preferences> = context.waktuDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    override val selectedZone: Flow<PrayerZone> = preferences
        .map { prefs ->
            PrayerZones.byCode(prefs[KEY_SELECTED_ZONE].orEmpty()) ?: PrayerZones.default
        }

    override val hasExplicitSelection: Flow<Boolean> = preferences
        .map { prefs -> prefs[KEY_ZONE_EXPLICIT] == true }

    override suspend fun current(): PrayerZone = selectedZone.first()

    override suspend fun isExplicitlySelected(): Boolean = hasExplicitSelection.first()

    override suspend fun set(zoneCode: String) {
        val zone = PrayerZones.byCode(zoneCode)
            ?: throw IllegalArgumentException("Zon tidak sah: $zoneCode")
        context.waktuDataStore.edit { prefs ->
            prefs[KEY_SELECTED_ZONE] = zone.code
            prefs[KEY_ZONE_EXPLICIT] = true
        }
    }

    /** Read-only legacy snapshot used once to seed registered places. */
    suspend fun legacySelection(): LegacyZoneSelection {
        // Do not map an IOException to emptyPreferences here: a transient read failure must not
        // be mistaken for a genuinely empty legacy state and silently lose the user's zone.
        val prefs = context.waktuDataStore.data.first()
        return LegacyZoneSelection(
            zoneCode = prefs[KEY_SELECTED_ZONE],
            explicit = prefs[KEY_ZONE_EXPLICIT] == true,
            placesMigrated = prefs[KEY_PLACES_MIGRATED] == true,
        )
    }

    suspend fun markPlacesMigrated() {
        context.waktuDataStore.edit { prefs -> prefs[KEY_PLACES_MIGRATED] = true }
    }

    private companion object {
        val KEY_SELECTED_ZONE = stringPreferencesKey("selected_zone")
        val KEY_ZONE_EXPLICIT = booleanPreferencesKey("zone_explicitly_selected")
        val KEY_PLACES_MIGRATED = booleanPreferencesKey("places_migrated")
    }
}
