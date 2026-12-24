package com.waktu.app.data.places

import com.waktu.app.data.preferences.DataStoreFavouriteZonesStore
import com.waktu.app.data.preferences.SelectedZoneStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Snapshot of the WKT-8 zone/favourite DataStore state. */
data class LegacyPlacesSnapshot(
    val selectedZoneCode: String?,
    val explicitSelection: Boolean,
    val favouriteCodes: Set<String>,
    val migrated: Boolean,
)

interface LegacyPlacesSource {
    suspend fun snapshot(): LegacyPlacesSnapshot

    suspend fun markMigrated()
}

/** The subset of the repository the upgrade needs; kept narrow for tests. */
interface PlacesImporter {
    suspend fun importLegacy(
        selectedZoneCode: String?,
        explicitSelection: Boolean,
        favouriteCodes: Set<String>,
    )
}

/**
 * Reads the pre-WKT-9 DataStore once and imports it into Room. The migration marker is written
 * only after the import succeeds. A transient DataStore I/O failure is retried; it is never
 * converted into "empty legacy data" and the marker must not be written in that case.
 */
class PlacesMigration(
    private val legacySource: LegacyPlacesSource,
    private val importer: PlacesImporter,
    private val readiness: PlacesReadiness,
    private val retryDelayMillis: Long = 500L,
) {
    suspend fun migrate() {
        var attempt = 0
        while (currentCoroutineContext().isActive) {
            try {
                val legacy = legacySource.snapshot()
                if (!legacy.migrated) {
                    importer.importLegacy(
                        selectedZoneCode = legacy.selectedZoneCode,
                        explicitSelection = legacy.explicitSelection,
                        favouriteCodes = legacy.favouriteCodes,
                    )
                    legacySource.markMigrated()
                }
                readiness.markReady()
                return
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                attempt++
                val backoff = if (retryDelayMillis <= 0L) {
                    0L
                } else {
                    (retryDelayMillis shl attempt.coerceAtMost(5))
                        .coerceAtMost(MAX_RETRY_DELAY_MILLIS)
                }
                delay(backoff)
            }
        }
    }

    private companion object {
        const val MAX_RETRY_DELAY_MILLIS = 30_000L
    }
}

class DataStoreLegacyPlacesSource(
    private val legacyZones: SelectedZoneStore,
    private val legacyFavourites: DataStoreFavouriteZonesStore,
) : LegacyPlacesSource {
    override suspend fun snapshot(): LegacyPlacesSnapshot {
        // These reads intentionally propagate IOException. Mapping a failed read to an empty
        // snapshot would permanently lose the user's old zone and favourite places.
        val zones = legacyZones.legacySelection()
        return LegacyPlacesSnapshot(
            selectedZoneCode = zones.zoneCode,
            explicitSelection = zones.explicit,
            favouriteCodes = if (zones.placesMigrated) emptySet() else legacyFavourites.legacyCodes(),
            migrated = zones.placesMigrated,
        )
    }

    override suspend fun markMigrated() {
        legacyZones.markPlacesMigrated()
    }
}
