package com.waktu.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.waktu.app.data.directory.PrayerZones
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

object FavouriteZoneCodes {
    /** Keeps only codes that still exist in the official e-Solat directory. */
    fun sanitize(raw: Set<String>?): Set<String> =
        raw.orEmpty()
            .mapNotNull { PrayerZones.byCode(it)?.code }
            .toSet()
}

private val Context.favouriteZonesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "favourite_zones",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface FavouriteZonesStore {
    val favouriteCodes: Flow<Set<String>>

    suspend fun toggle(zoneCode: String)

    suspend fun current(): Set<String>
}

class DataStoreFavouriteZonesStore(
    private val context: Context,
) : FavouriteZonesStore {
    private val preferences: Flow<Preferences> = context.favouriteZonesDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    override val favouriteCodes: Flow<Set<String>> = preferences
        .map { prefs -> FavouriteZoneCodes.sanitize(prefs[KEY_FAVOURITES]) }

    override suspend fun toggle(zoneCode: String) {
        val zone = PrayerZones.byCode(zoneCode)
            ?: throw IllegalArgumentException("Zon tidak sah: $zoneCode")
        context.favouriteZonesDataStore.edit { prefs ->
            val current = FavouriteZoneCodes.sanitize(prefs[KEY_FAVOURITES])
            prefs[KEY_FAVOURITES] = if (zone.code in current) {
                current - zone.code
            } else {
                current + zone.code
            }
        }
    }

    override suspend fun current(): Set<String> = favouriteCodes.first()

    /** Read-only legacy snapshot used once to seed registered places. */
    suspend fun legacyCodes(): Set<String> {
        // Propagate I/O failures so the one-time import retries instead of marking success with
        // an empty favourite list.
        val prefs = context.favouriteZonesDataStore.data.first()
        return FavouriteZoneCodes.sanitize(prefs[KEY_FAVOURITES])
    }

    private companion object {
        val KEY_FAVOURITES = stringSetPreferencesKey("favourite_zone_codes")
    }
}
