package com.waktu.app.data.timetable

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

data class PrayerDay(
    val zoneCode: String,
    val date: LocalDate,
    val hijri: String,
    val imsak: LocalTime,
    val fajr: LocalTime,
    val syuruk: LocalTime,
    val dhuha: LocalTime,
    val dhuhr: LocalTime,
    val asr: LocalTime,
    val maghrib: LocalTime,
    val isha: LocalTime,
    val sourceUrl: String,
    val fetchedAt: Instant,
)

interface TimetableRemote {
    suspend fun fetch(zone: String, start: LocalDate, end: LocalDate): String
}

interface TimetableStore {
    fun observeDay(zone: String, date: LocalDate): Flow<PrayerDay?>

    fun observeRange(zone: String, start: LocalDate, end: LocalDate): Flow<List<PrayerDay>>

    suspend fun getRange(zone: String, start: LocalDate, end: LocalDate): List<PrayerDay>

    suspend fun latestFetchedAt(zone: String): Instant?

    suspend fun contains(zone: String, date: LocalDate): Boolean

    /** Atomically replaces one validated date range while retaining other cached ranges. */
    suspend fun replaceRange(zone: String, start: LocalDate, end: LocalDate, days: List<PrayerDay>)
}

sealed interface RefreshResult {
    data class Success(
        val zone: String,
        val start: LocalDate,
        val end: LocalDate,
        val fetchedAt: Instant,
    ) : RefreshResult

    data class Skipped(val zone: String) : RefreshResult

    /** Some years were stored, but at least one target year failed; other years stay cached. */
    data class Partial(
        val zone: String,
        val storedYears: List<Int>,
        val missingYears: List<Int>,
        val reason: String,
        val fetchedAt: Instant,
    ) : RefreshResult

    data class Failure(
        val zone: String,
        val reason: String,
        val cause: Throwable? = null,
    ) : RefreshResult
}

sealed class TimetableException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Network(message: String, cause: Throwable? = null) : TimetableException(message, cause)

    class InvalidPayload(message: String) : TimetableException(message)

    class ZoneMismatch(
        val expected: String,
        val actual: String?,
    ) : TimetableException("Zon JAKIM tidak sepadan: dijangka $expected, diterima ${actual ?: "tiada"}")

    class Coverage(message: String) : TimetableException(message)
}
