package com.waktu.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(tableName = "prayer_days", primaryKeys = ["zone_code", "date"])
data class PrayerDayEntity(
    @ColumnInfo(name = "zone_code") val zoneCode: String,
    @ColumnInfo(name = "date") val date: String,
    @ColumnInfo(name = "hijri") val hijri: String,
    @ColumnInfo(name = "imsak") val imsak: String,
    @ColumnInfo(name = "fajr") val fajr: String,
    @ColumnInfo(name = "syuruk") val syuruk: String,
    @ColumnInfo(name = "dhuha") val dhuha: String,
    @ColumnInfo(name = "dhuhr") val dhuhr: String,
    @ColumnInfo(name = "asr") val asr: String,
    @ColumnInfo(name = "maghrib") val maghrib: String,
    @ColumnInfo(name = "isha") val isha: String,
    @ColumnInfo(name = "source_url") val sourceUrl: String,
    @ColumnInfo(name = "fetched_at") val fetchedAtEpochMillis: Long,
)
