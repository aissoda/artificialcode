package com.waktu.app.data.places

import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.preferences.ZoneSelectionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Zone selection backed by registered places. There is no second active-zone field: the
 * active place row is the only authority, and a never-confirmed default remains non-explicit.
 */
class PlacesZoneSelectionStore(
    private val repository: PlacesRepository,
) : ZoneSelectionStore {
    override val selectedZone: Flow<PrayerZone> = repository.activePlace
        .map { place -> place?.zone ?: PrayerZones.default }
        .distinctUntilChanged()

    override val hasExplicitSelection: Flow<Boolean> = repository.activePlace
        .map { place -> place?.isConfirmed == true }
        .distinctUntilChanged()

    override suspend fun current(): PrayerZone =
        repository.activePlace.first()?.zone ?: PrayerZones.default

    override suspend fun isExplicitlySelected(): Boolean =
        repository.activePlace.first()?.isConfirmed == true

    override suspend fun set(zoneCode: String) {
        repository.selectZone(zoneCode)
    }
}
