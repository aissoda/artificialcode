package com.waktu.app.data.places

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones

/**
 * A user-registered prayer place. Several places may share one official zone, each with its
 * own label. [isActive] is the single source of truth for the zone shown and used by alarms.
 */
data class SavedPlace(
    val id: Long,
    val label: String,
    val zoneCode: String,
    val isFavourite: Boolean,
    val isDefault: Boolean,
    val isActive: Boolean,
    val isConfirmed: Boolean,
) {
    val zone: PrayerZone
        get() = PrayerZones.byCode(zoneCode) ?: PrayerZones.default

    val displayLabel: String
        get() = label.ifBlank { zone.locality }
}

@Entity(
    tableName = "saved_places",
    indices = [Index("zone_code")],
)
data class SavedPlaceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val label: String,
    @ColumnInfo(name = "zone_code")
    val zoneCode: String,
    @ColumnInfo(name = "is_favourite")
    val isFavourite: Boolean,
    @ColumnInfo(name = "is_default")
    val isDefault: Boolean,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean,
    @ColumnInfo(name = "is_confirmed")
    val isConfirmed: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
) {
    fun toDomain(): SavedPlace = SavedPlace(
        id = id,
        label = label,
        zoneCode = zoneCode,
        isFavourite = isFavourite,
        isDefault = isDefault,
        isActive = isActive,
        isConfirmed = isConfirmed,
    )
}
