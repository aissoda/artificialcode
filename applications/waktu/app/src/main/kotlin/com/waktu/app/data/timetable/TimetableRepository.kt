package com.waktu.app.data.timetable

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class TimetableRepository(
    private val remote: TimetableRemote,
    private val store: TimetableStore,
    private val clock: Clock = MalaysiaTime.clock(),
) {
    private val lock = Any()
    private val inFlight = mutableMapOf<String, InFlight>()

    fun observeDay(zone: String, date: LocalDate): Flow<PrayerDay?> =
        store.observeDay(zone, date)

    fun observeRange(zone: String, start: LocalDate, end: LocalDate): Flow<List<PrayerDay>> =
        store.observeRange(zone, start, end)

    suspend fun cachedRange(zone: String, start: LocalDate, end: LocalDate): List<PrayerDay> =
        store.getRange(zone, start, end)

    suspend fun refresh(zone: String, force: Boolean = false): RefreshResult {
        val leader: InFlight
        val isFollower: Boolean
        synchronized(lock) {
            val current = inFlight[zone]
            if (current != null) {
                leader = current
                isFollower = true
            } else {
                leader = InFlight(zone)
                inFlight[zone] = leader
                isFollower = false
            }
        }
        if (isFollower) return leader.result.await()

        try {
            val result = performRefresh(zone, force)
            leader.result.complete(result)
            return result
        } catch (error: Throwable) {
            leader.result.completeExceptionally(error)
            throw error
        } finally {
            synchronized(lock) {
                if (inFlight[zone] === leader) inFlight.remove(zone)
            }
        }
    }

    private suspend fun performRefresh(zone: String, force: Boolean): RefreshResult {
        val now = clock.instant()
        val today = MalaysiaTime.today(clock)

        if (!force) {
            val latest = store.latestFetchedAt(zone)
            if (latest != null &&
                Duration.between(latest, now) < MIN_REFRESH_INTERVAL &&
                store.contains(zone, today)
            ) {
                return RefreshResult.Skipped(zone)
            }
        }

        val years = RefreshWindow.yearsFor(today)
        val storedYears = mutableListOf<Int>()
        val failures = mutableListOf<YearFailure>()

        for (year in years) {
            val start = LocalDate.of(year, 1, 1)
            val end = LocalDate.of(year, 12, 31)
            val sourceUrl = EsolatUrls.sourceUrl(zone, start, end)
            try {
                val body = remote.fetch(zone, start, end)
                val days = TimetableParser.parse(
                    jsonText = body,
                    requestedZone = zone,
                    expectedStart = start,
                    expectedEnd = end,
                    sourceUrl = sourceUrl,
                    fetchedAt = now,
                )
                validateCoverage(days, start, end)
                store.replaceRange(zone, start, end, days)
                storedYears += year
            } catch (error: CancellationException) {
                throw error
            } catch (error: TimetableException) {
                failures += YearFailure(
                    year = year,
                    reason = error.message ?: "Jadual JAKIM tidak sah.",
                    cause = error,
                )
            } catch (error: IOException) {
                failures += YearFailure(
                    year = year,
                    reason = "Rangkaian tidak tersedia. Data tersimpan dikekalkan.",
                    cause = error,
                )
            } catch (error: Exception) {
                failures += YearFailure(
                    year = year,
                    reason = "Gagal memuatkan jadual. Data tersimpan dikekalkan.",
                    cause = error,
                )
            }
        }

        val firstFailure = failures.firstOrNull()
        if (storedYears.isEmpty() && firstFailure != null) {
            return RefreshResult.Failure(zone, firstFailure.reason, firstFailure.cause)
        }

        val coverageStart = LocalDate.of(years.first(), 1, 1)
        val coverageEnd = LocalDate.of(years.last(), 12, 31)
        return if (failures.isEmpty()) {
            RefreshResult.Success(
                zone = zone,
                start = coverageStart,
                end = coverageEnd,
                fetchedAt = now,
            )
        } else {
            RefreshResult.Partial(
                zone = zone,
                storedYears = storedYears.toList(),
                missingYears = failures.map { it.year },
                reason = failures.joinToString(" ") { "${it.year}: ${it.reason}" },
                fetchedAt = now,
            )
        }
    }

    private fun validateCoverage(days: List<PrayerDay>, start: LocalDate, end: LocalDate) {
        if (days.isEmpty() || days.first().date != start || days.last().date != end) {
            throw TimetableException.Coverage("Liputan tarikh tidak lengkap.")
        }
        days.zipWithNext().forEach { (current, next) ->
            if (next.date != current.date.plusDays(1)) {
                throw TimetableException.Coverage(
                    "Liputan tarikh tidak berturutan antara ${current.date} dan ${next.date}.",
                )
            }
        }
    }

    private class InFlight(val zone: String) {
        val result = CompletableDeferred<RefreshResult>()
    }

    private data class YearFailure(
        val year: Int,
        val reason: String,
        val cause: Throwable?,
    )

    companion object {
        val MIN_REFRESH_INTERVAL: Duration = Duration.ofHours(6)
    }
}
