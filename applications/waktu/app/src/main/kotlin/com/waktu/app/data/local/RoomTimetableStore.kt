package com.waktu.app.data.local

import androidx.room.withTransaction
import com.waktu.app.data.timetable.PrayerDay
import com.waktu.app.data.timetable.TimetableStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class RoomTimetableStore(
    private val database: WaktuDatabase,
) : TimetableStore {
    private val dao = database.prayerDayDao()

    override fun observeDay(zone: String, date: LocalDate): Flow<PrayerDay?> =
        dao.observeDay(zone, date.toString()).map { entity -> entity?.toDomain() }

    override fun observeRange(
        zone: String,
        start: LocalDate,
        end: LocalDate,
    ): Flow<List<PrayerDay>> =
        dao.observeRange(zone, start.toString(), end.toString()).map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun getRange(
        zone: String,
        start: LocalDate,
        end: LocalDate,
    ): List<PrayerDay> =
        dao.getRange(zone, start.toString(), end.toString()).map { it.toDomain() }

    override suspend fun latestFetchedAt(zone: String): Instant? =
        dao.latestFetchedAt(zone)?.let(Instant::ofEpochMilli)

    override suspend fun contains(zone: String, date: LocalDate): Boolean =
        dao.contains(zone, date.toString())

    override suspend fun replaceRange(
        zone: String,
        start: LocalDate,
        end: LocalDate,
        days: List<PrayerDay>,
    ) {
        require(days.isNotEmpty()) { "Tiada rekod untuk disimpan bagi $start hingga $end." }
        require(days.all { it.zoneCode == zone }) { "Semua rekod mesti untuk zon $zone." }
        require(days.all { !it.date.isBefore(start) && !it.date.isAfter(end) }) {
            "Semua rekod mesti berada dalam julat $start hingga $end."
        }
        val entities = days.map { it.toEntity() }
        database.withTransaction {
            dao.deleteRange(zone, start.toString(), end.toString())
            dao.insertAll(entities)
        }
    }

    private fun PrayerDayEntity.toDomain(): PrayerDay = PrayerDay(
        zoneCode = zoneCode,
        date = LocalDate.parse(date),
        hijri = hijri,
        imsak = LocalTime.parse(imsak),
        fajr = LocalTime.parse(fajr),
        syuruk = LocalTime.parse(syuruk),
        dhuha = LocalTime.parse(dhuha),
        dhuhr = LocalTime.parse(dhuhr),
        asr = LocalTime.parse(asr),
        maghrib = LocalTime.parse(maghrib),
        isha = LocalTime.parse(isha),
        sourceUrl = sourceUrl,
        fetchedAt = Instant.ofEpochMilli(fetchedAtEpochMillis),
    )

    private fun PrayerDay.toEntity(): PrayerDayEntity = PrayerDayEntity(
        zoneCode = zoneCode,
        date = date.toString(),
        hijri = hijri,
        imsak = imsak.toString(),
        fajr = fajr.toString(),
        syuruk = syuruk.toString(),
        dhuha = dhuha.toString(),
        dhuhr = dhuhr.toString(),
        asr = asr.toString(),
        maghrib = maghrib.toString(),
        isha = isha.toString(),
        sourceUrl = sourceUrl,
        fetchedAtEpochMillis = fetchedAt.toEpochMilli(),
    )
}
