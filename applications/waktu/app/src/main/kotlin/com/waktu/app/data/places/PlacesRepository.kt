package com.waktu.app.data.places

import androidx.room.withTransaction
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.local.WaktuDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock

/**
 * The only writer for registered places. Active/default flags live in one Room table, so the
 * UI, zone selection and alarm reconciliation cannot disagree about the active zone.
 */
class PlacesRepository(
    private val database: WaktuDatabase,
    private val dao: SavedPlaceDao = database.savedPlaceDao(),
    private val clock: Clock = Clock.systemUTC(),
    private val readiness: PlacesReadiness? = null,
) : PlacesImporter {
    private val selectionMutex = Mutex()

    private suspend fun awaitReady() {
        readiness?.await()
    }

    val places: Flow<List<SavedPlace>> = dao.observeAll()
        .onStart { awaitReady() }
        .map { rows -> rows.mapNotNull { row -> row.toDomainOrNull() } }

    val activePlace: Flow<SavedPlace?> = dao.observeActive()
        .onStart { awaitReady() }
        .map { row -> row?.toDomainOrNull() }

    suspend fun all(): List<SavedPlace> {
        awaitReady()
        return dao.getAll().mapNotNull { it.toDomainOrNull() }
    }

    suspend fun current(): SavedPlace? {
        awaitReady()
        return dao.observeActive().first()?.toDomainOrNull()
    }

    suspend fun add(
        label: String,
        zoneCode: String,
        makeActive: Boolean = false,
        makeDefault: Boolean = false,
        favourite: Boolean = false,
    ): SavedPlace {
        awaitReady()
        val cleanLabel = label.trim()
        require(cleanLabel.isNotEmpty()) { "Label tempat diperlukan." }
        val zone = PrayerZones.byCode(zoneCode)
            ?: throw IllegalArgumentException("Zon tidak sah: $zoneCode")
        return database.withTransaction {
            val first = dao.count() == 0
            val active = first || makeActive
            val default = first || makeDefault
            if (active) dao.clearActive()
            if (default) dao.clearDefault()
            val entity = SavedPlaceEntity(
                label = cleanLabel,
                zoneCode = zone.code,
                isFavourite = favourite,
                isDefault = default,
                isActive = active,
                isConfirmed = true,
                createdAt = clock.millis(),
            )
            val id = dao.insert(entity)
            entity.copy(id = id).toDomain()
        }
    }

    suspend fun updateLabel(id: Long, label: String) {
        awaitReady()
        val cleanLabel = label.trim()
        require(cleanLabel.isNotEmpty()) { "Label tempat diperlukan." }
        database.withTransaction {
            val row = dao.get(id) ?: return@withTransaction
            dao.update(row.copy(label = cleanLabel))
        }
    }

    suspend fun activate(id: Long) {
        awaitReady()
        database.withTransaction {
            val row = dao.get(id) ?: return@withTransaction
            dao.clearActive()
            dao.update(row.copy(isActive = true, isConfirmed = true))
        }
    }

    suspend fun setDefault(id: Long) {
        awaitReady()
        database.withTransaction {
            val row = dao.get(id) ?: return@withTransaction
            dao.clearDefault()
            dao.update(row.copy(isDefault = true))
        }
    }

    suspend fun toggleFavourite(id: Long) {
        awaitReady()
        database.withTransaction {
            val row = dao.get(id) ?: return@withTransaction
            dao.update(row.copy(isFavourite = !row.isFavourite))
        }
    }

    /**
     * Selection from the official zone directory. Reuses a registered place for that zone when
     * possible; otherwise creates a confirmed place. Never called from GPS without user action.
     */
    suspend fun selectZone(zoneCode: String): SavedPlace {
        awaitReady()
        val zone = PrayerZones.byCode(zoneCode)
            ?: throw IllegalArgumentException("Zon tidak sah: $zoneCode")
        return selectionMutex.withLock {
            database.withTransaction {
                val existing = dao.forZone(zone.code).firstOrNull()
                if (existing != null) {
                    dao.clearActive()
                    val activated = existing.copy(isActive = true, isConfirmed = true)
                    dao.update(activated)
                    activated.toDomain()
                } else {
                    val first = dao.count() == 0
                    // Activating a new zone must not silently replace a default the user chose.
                    val makeDefault = first || dao.getAll().none { it.isDefault }
                    dao.clearActive()
                    if (makeDefault) dao.clearDefault()
                    val entity = SavedPlaceEntity(
                        label = zone.locality,
                        zoneCode = zone.code,
                        isFavourite = false,
                        isDefault = makeDefault,
                        isActive = true,
                        isConfirmed = true,
                        createdAt = clock.millis(),
                    )
                    entity.copy(id = dao.insert(entity)).toDomain()
                }
            }
        }
    }

    suspend fun toggleFavouriteForZone(zoneCode: String) {
        awaitReady()
        val zone = PrayerZones.byCode(zoneCode)
            ?: throw IllegalArgumentException("Zon tidak sah: $zoneCode")
        selectionMutex.withLock {
            val existing = dao.forZone(zone.code).firstOrNull()
            if (existing != null) {
                toggleFavourite(existing.id)
            } else {
                add(label = zone.locality, zoneCode = zone.code, favourite = true)
            }
        }
    }

    suspend fun remove(id: Long) {
        awaitReady()
        database.withTransaction {
            val row = dao.get(id) ?: return@withTransaction
            dao.delete(id)
            val remaining = dao.getAll()
            val activeId = if (row.isActive) {
                remaining.firstOrNull { it.isDefault }?.id ?: remaining.firstOrNull()?.id
            } else {
                remaining.firstOrNull { it.isActive }?.id
            }
            val defaultId = if (row.isDefault) {
                remaining.firstOrNull()?.id
            } else {
                remaining.firstOrNull { it.isDefault }?.id
            }
            dao.clearActive()
            dao.clearDefault()
            remaining.filter { it.id == activeId || it.id == defaultId }.forEach { item ->
                dao.update(
                    item.copy(
                        isActive = item.id == activeId,
                        isDefault = item.id == defaultId,
                    ),
                )
            }
        }
    }

    /**
     * Upgrades WKT-8 settings once. The old explicit zone becomes the active/default place;
     * old favourite zones become saved favourite places. A never-confirmed default zone stays
     * unconfirmed so alarms remain blocked until the user explicitly chooses a place.
     */
    override suspend fun importLegacy(
        selectedZoneCode: String?,
        explicitSelection: Boolean,
        favouriteCodes: Set<String>,
    ) {
        database.withTransaction {
            if (dao.count() > 0) return@withTransaction
            val resolvedZone = PrayerZones.byCode(selectedZoneCode.orEmpty())
            val activeZone = resolvedZone ?: PrayerZones.default
            val favourites = favouriteCodes.mapNotNull { PrayerZones.byCode(it)?.code }.toSet()
            dao.insert(
                SavedPlaceEntity(
                    label = activeZone.locality,
                    zoneCode = activeZone.code,
                    isFavourite = activeZone.code in favourites,
                    isDefault = true,
                    isActive = true,
                    // A fallback WLY01 is only a display default. It must never become an
                    // explicit selection merely because the old marker claimed one.
                    isConfirmed = explicitSelection && resolvedZone != null,
                    createdAt = clock.millis(),
                ),
            )
            favourites.filter { it != activeZone.code }.forEach { code ->
                val zone = PrayerZones.byCode(code) ?: return@forEach
                dao.insert(
                    SavedPlaceEntity(
                        label = zone.locality,
                        zoneCode = zone.code,
                        isFavourite = true,
                        isDefault = false,
                        isActive = false,
                        isConfirmed = true,
                        createdAt = clock.millis(),
                    ),
                )
            }
        }
    }

    private fun SavedPlaceEntity.toDomainOrNull(): SavedPlace? =
        if (PrayerZones.byCode(zoneCode) == null) null else toDomain()
}
