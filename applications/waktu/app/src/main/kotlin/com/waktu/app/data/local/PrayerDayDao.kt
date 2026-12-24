package com.waktu.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PrayerDayDao {
    @Query("SELECT * FROM prayer_days WHERE zone_code = :zone AND date = :date LIMIT 1")
    fun observeDay(zone: String, date: String): Flow<PrayerDayEntity?>

    @Query(
        "SELECT * FROM prayer_days WHERE zone_code = :zone AND date BETWEEN :start AND :end ORDER BY date",
    )
    fun observeRange(zone: String, start: String, end: String): Flow<List<PrayerDayEntity>>

    @Query(
        "SELECT * FROM prayer_days WHERE zone_code = :zone AND date BETWEEN :start AND :end ORDER BY date",
    )
    suspend fun getRange(zone: String, start: String, end: String): List<PrayerDayEntity>

    @Query("SELECT MAX(fetched_at) FROM prayer_days WHERE zone_code = :zone")
    suspend fun latestFetchedAt(zone: String): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM prayer_days WHERE zone_code = :zone AND date = :date)")
    suspend fun contains(zone: String, date: String): Boolean

    @Query("DELETE FROM prayer_days WHERE zone_code = :zone AND date BETWEEN :start AND :end")
    suspend fun deleteRange(zone: String, start: String, end: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(days: List<PrayerDayEntity>)
}
