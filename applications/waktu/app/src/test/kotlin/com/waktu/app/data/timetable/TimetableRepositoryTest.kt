package com.waktu.app.data.timetable

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class TimetableRepositoryTest {
    private val malaysia = MalaysiaTime.zone
    private val fetchedAt = Instant.parse("2026-06-01T02:00:00Z")

    @Test
    fun `refresh stores a complete annual timetable with provenance`() = runTest {
        val clock = MutableClock(Instant.parse("2026-06-01T02:00:00Z"), malaysia)
        val store = FakeTimetableStore()
        val remote = FakeTimetableRemote { zone, _, start ->
            annualPayload(start.year, zone = zone)
        }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02")

        assertTrue(result is RefreshResult.Success)
        result as RefreshResult.Success
        assertEquals(LocalDate.of(2026, 1, 1), result.start)
        assertEquals(LocalDate.of(2026, 12, 31), result.end)
        assertEquals(365, store.days.value.size)
        assertEquals(LocalDate.of(2026, 1, 1), store.days.value.first().date)
        assertEquals(fetchedAt, store.days.value.first().fetchedAt)
        assertTrue(store.days.value.first().sourceUrl.contains("zone=PRK02"))
        assertTrue(store.days.value.first().sourceUrl.contains("datestart=2026-01-01"))
        assertTrue(store.days.value.first().sourceUrl.contains("dateend=2026-12-31"))
    }

    @Test
    fun `rollover refresh stores contiguous coverage across the year boundary`() = runTest {
        val clock = MutableClock(Instant.parse("2026-12-20T02:00:00Z"), malaysia)
        val store = FakeTimetableStore()
        val remote = FakeTimetableRemote { zone, _, start ->
            annualPayload(start.year, zone = zone)
        }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02")

        assertTrue(result is RefreshResult.Success)
        assertEquals(730, store.days.value.size)
        assertEquals(LocalDate.of(2026, 1, 1), store.days.value.first().date)
        assertEquals(LocalDate.of(2027, 12, 31), store.days.value.last().date)
        store.days.value.zipWithNext().forEach { (current, next) ->
            assertEquals(current.date.plusDays(1), next.date)
        }
    }

    @Test
    fun `mismatched zone keeps the last good timetable`() = runTest {
        val clock = MutableClock(Instant.parse("2026-06-01T02:00:00Z"), malaysia)
        val lastGood = lastGoodDay()
        val store = FakeTimetableStore(listOf(lastGood))
        val remote = FakeTimetableRemote { _, _, start ->
            annualPayload(start.year, zone = "SGR01")
        }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02", force = true)

        assertTrue(result is RefreshResult.Failure)
        assertEquals(listOf(lastGood), store.days.value)
        assertEquals(0, store.replaceCount)
    }

    @Test
    fun `malformed payload keeps the last good timetable`() = runTest {
        val clock = MutableClock(Instant.parse("2026-06-01T02:00:00Z"), malaysia)
        val lastGood = lastGoodDay()
        val store = FakeTimetableStore(listOf(lastGood))
        val remote = FakeTimetableRemote { _, _, _ -> "{not-json" }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02", force = true)

        assertTrue(result is RefreshResult.Failure)
        assertEquals(listOf(lastGood), store.days.value)
        assertEquals(0, store.replaceCount)
    }

    @Test
    fun `offline refresh preserves the last good timetable`() = runTest {
        val clock = MutableClock(Instant.parse("2026-06-01T02:00:00Z"), malaysia)
        val lastGood = lastGoodDay()
        val store = FakeTimetableStore(listOf(lastGood))
        val remote = FakeTimetableRemote { _, _, _ -> throw IOException("offline") }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02", force = true)

        assertTrue(result is RefreshResult.Failure)
        assertEquals(listOf(lastGood), store.days.value)
    }

    @Test
    fun `no cached timetable yields no data instead of invented times`() = runTest {
        val clock = MutableClock(Instant.parse("2026-06-01T02:00:00Z"), malaysia)
        val store = FakeTimetableStore()
        val remote = FakeTimetableRemote { _, _, _ -> throw IOException("offline") }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02")

        assertTrue(result is RefreshResult.Failure)
        assertNull(repository.observeDay("PRK02", LocalDate.of(2026, 6, 1)).first())
    }

    @Test
    fun `repeated refresh is deduplicated inside the refresh window`() = runTest {
        val clock = MutableClock(Instant.parse("2026-06-01T02:00:00Z"), malaysia)
        val store = FakeTimetableStore()
        val remote = FakeTimetableRemote { zone, _, start ->
            annualPayload(start.year, zone = zone)
        }
        val repository = TimetableRepository(remote, store, clock)

        val first = repository.refresh("PRK02")
        val second = repository.refresh("PRK02")

        assertTrue(first is RefreshResult.Success)
        assertTrue(second is RefreshResult.Skipped)
        assertEquals(1, remote.calls.size)
    }

    @Test
    fun `forced refresh bypasses the refresh window`() = runTest {
        val clock = MutableClock(Instant.parse("2026-06-01T02:00:00Z"), malaysia)
        val store = FakeTimetableStore()
        val remote = FakeTimetableRemote { zone, _, start ->
            annualPayload(start.year, zone = zone)
        }
        val repository = TimetableRepository(remote, store, clock)

        repository.refresh("PRK02")
        val forced = repository.refresh("PRK02", force = true)

        assertTrue(forced is RefreshResult.Success)
        assertEquals(2, remote.calls.size)
    }

    @Test
    fun `refresh runs when today is not covered even if data was fetched recently`() = runTest {
        val now = Instant.parse("2026-06-01T02:00:00Z")
        val clock = MutableClock(now, malaysia)
        val yesterdaysYear = lastGoodDay(date = LocalDate.of(2025, 6, 1), fetchedAt = now)
        val store = FakeTimetableStore(listOf(yesterdaysYear))
        val remote = FakeTimetableRemote { zone, _, start ->
            annualPayload(start.year, zone = zone)
        }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02")

        assertTrue(result is RefreshResult.Success)
        assertEquals(1, remote.calls.size)
        assertEquals(
            LocalDate.of(2026, 1, 1),
            store.days.value.first { it.date.year == 2026 }.date,
        )
    }

    @Test
    fun `December cold cache keeps current year when next year is unavailable`() = runTest {
        val clock = MutableClock(Instant.parse("2026-12-20T02:00:00Z"), malaysia)
        val store = FakeTimetableStore()
        val remote = FakeTimetableRemote { zone, _, start ->
            if (start.year == 2027) throw IOException("future year not published")
            annualPayload(start.year, zone = zone)
        }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02")

        assertTrue(result is RefreshResult.Partial)
        result as RefreshResult.Partial
        assertEquals(listOf(2026), result.storedYears)
        assertEquals(listOf(2027), result.missingYears)
        assertEquals(365, store.days.value.count { it.date.year == 2026 })
        assertEquals(0, store.days.value.count { it.date.year == 2027 })
        assertEquals(1, store.replaceCount)
        assertEquals(
            LocalDate.of(2026, 12, 20),
            repository.observeDay("PRK02", LocalDate.of(2026, 12, 20)).first()?.date,
        )
    }

    @Test
    fun `failed year keeps its valid cache while another year is refreshed`() = runTest {
        val clock = MutableClock(Instant.parse("2026-12-20T02:00:00Z"), malaysia)
        val oldFetchedAt = Instant.parse("2026-12-01T02:00:00Z")
        val cached = annualDays(2026, LocalTime.of(5, 0), oldFetchedAt) +
            annualDays(2027, LocalTime.of(5, 0), oldFetchedAt)
        val store = FakeTimetableStore(cached)
        val remote = FakeTimetableRemote { zone, _, start ->
            if (start.year == 2027) "{corrupt" else annualPayload(start.year, zone = zone, time = "06:10:00")
        }
        val repository = TimetableRepository(remote, store, clock)

        val result = repository.refresh("PRK02", force = true)

        assertTrue(result is RefreshResult.Partial)
        result as RefreshResult.Partial
        assertEquals(listOf(2026), result.storedYears)
        assertEquals(listOf(2027), result.missingYears)
        assertEquals(1, store.replaceCount)
        assertEquals(
            LocalTime.of(6, 10),
            store.days.value.first { it.date == LocalDate.of(2026, 1, 1) }.fajr,
        )
        assertEquals(
            LocalTime.of(5, 0),
            store.days.value.first { it.date == LocalDate.of(2027, 1, 1) }.fajr,
        )
        assertEquals(365, store.days.value.count { it.date.year == 2027 })
    }

    @Test
    fun `concurrent forced refreshes share one network request`() = runTest {
        val clock = MutableClock(Instant.parse("2026-06-01T02:00:00Z"), malaysia)
        val store = FakeTimetableStore()
        val gate = CompletableDeferred<Unit>()
        val remote = FakeTimetableRemote(gate = gate) { zone, _, start ->
            annualPayload(start.year, zone = zone)
        }
        val repository = TimetableRepository(remote, store, clock)

        val first = async(start = CoroutineStart.UNDISPATCHED) {
            repository.refresh("PRK02", force = true)
        }
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            repository.refresh("PRK02", force = true)
        }
        gate.complete(Unit)
        val results = awaitAll(first, second)

        assertEquals(1, remote.calls.size)
        assertTrue(results[0] is RefreshResult.Success)
        assertSame(results[0], results[1])
        assertEquals(1, store.replaceCount)
    }

    private fun annualDays(
        year: Int,
        fajr: LocalTime,
        fetchedAt: Instant,
    ): List<PrayerDay> = generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }
        .takeWhile { it.year == year }
        .map { date ->
            PrayerDay(
                zoneCode = "PRK02",
                date = date,
                hijri = "1447-01-01",
                imsak = LocalTime.of(4, 56),
                fajr = fajr,
                syuruk = LocalTime.of(7, 20),
                dhuha = LocalTime.of(7, 35),
                dhuhr = LocalTime.of(13, 20),
                asr = LocalTime.of(16, 44),
                maghrib = LocalTime.of(19, 16),
                isha = LocalTime.of(20, 31),
                sourceUrl = "https://www.e-solat.gov.my/",
                fetchedAt = fetchedAt,
            )
        }
        .toList()

    private fun lastGoodDay(
        date: LocalDate = LocalDate.of(2026, 6, 1),
        fetchedAt: Instant = this.fetchedAt,
    ) = PrayerDay(
        zoneCode = "PRK02",
        date = date,
        hijri = "1447-12-15",
        imsak = java.time.LocalTime.of(5, 56),
        fajr = java.time.LocalTime.of(6, 10),
        syuruk = java.time.LocalTime.of(7, 20),
        dhuha = java.time.LocalTime.of(7, 35),
        dhuhr = java.time.LocalTime.of(13, 20),
        asr = java.time.LocalTime.of(16, 44),
        maghrib = java.time.LocalTime.of(19, 16),
        isha = java.time.LocalTime.of(20, 31),
        sourceUrl = "https://www.e-solat.gov.my/",
        fetchedAt = fetchedAt,
    )

    private class MutableClock(
        var instant: Instant,
        private val zone: ZoneId,
    ) : Clock() {
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)
        override fun instant(): Instant = instant
    }

    private class FakeTimetableRemote(
        private val gate: CompletableDeferred<Unit>? = null,
        private val response: (String, LocalDate, LocalDate) -> String,
    ) : TimetableRemote {
        val calls = mutableListOf<Triple<String, LocalDate, LocalDate>>()

        override suspend fun fetch(zone: String, start: LocalDate, end: LocalDate): String {
            calls += Triple(zone, start, end)
            gate?.await()
            return response(zone, start, end)
        }
    }

    private class FakeTimetableStore(
        initial: List<PrayerDay> = emptyList(),
    ) : TimetableStore {
        val days = MutableStateFlow(initial)
        var replaceCount = 0

        override fun observeDay(zone: String, date: LocalDate): Flow<PrayerDay?> =
            days.map { all -> all.firstOrNull { it.zoneCode == zone && it.date == date } }

        override fun observeRange(
            zone: String,
            start: LocalDate,
            end: LocalDate,
        ): Flow<List<PrayerDay>> = days.map { all ->
            all.filter { it.zoneCode == zone && !it.date.isBefore(start) && !it.date.isAfter(end) }
        }

        override suspend fun getRange(zone: String, start: LocalDate, end: LocalDate): List<PrayerDay> =
            days.value.filter {
                it.zoneCode == zone && !it.date.isBefore(start) && !it.date.isAfter(end)
            }

        override suspend fun latestFetchedAt(zone: String): Instant? =
            days.value.filter { it.zoneCode == zone }.maxOfOrNull { it.fetchedAt }

        override suspend fun contains(zone: String, date: LocalDate): Boolean =
            days.value.any { it.zoneCode == zone && it.date == date }

        override suspend fun replaceRange(
            zone: String,
            start: LocalDate,
            end: LocalDate,
            days: List<PrayerDay>,
        ) {
            require(days.isNotEmpty())
            require(days.all { it.zoneCode == zone })
            require(days.all { !it.date.isBefore(start) && !it.date.isAfter(end) })
            val retained = this.days.value.filterNot {
                it.zoneCode == zone && !it.date.isBefore(start) && !it.date.isAfter(end)
            }
            this.days.value = (retained + days).sortedWith(compareBy({ it.zoneCode }, { it.date }))
            replaceCount++
        }
    }
}
