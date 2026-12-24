package com.waktu.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Durable proof that one dated prayer occurrence has already been delivered.
 *
 * The alarm key is the primary key, so the first delivery claim wins and later deliveries of
 * the same occurrence (including after process death) are ignored.
 */
@Entity(tableName = "alarm_deliveries")
data class AlarmDeliveryEntity(
    @PrimaryKey
    @ColumnInfo(name = "alarm_key")
    val alarmKey: String,
    @ColumnInfo(name = "zone_code")
    val zoneCode: String,
    @ColumnInfo(name = "prayer_date")
    val prayerDate: String,
    @ColumnInfo(name = "prayer")
    val prayer: String,
    @ColumnInfo(name = "trigger_at")
    val triggerAtMillis: Long,
    @ColumnInfo(name = "claimed_at")
    val claimedAtMillis: Long,
)
