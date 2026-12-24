package com.waktu.app.ui

import androidx.lifecycle.viewModelScope
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.preferences.ZoneSelectionStore
import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.PrayerDay
import com.waktu.app.data.timetable.TimetableRemote
import com.waktu.app.data.timetable.TimetableRepository
import com.waktu.app.data.timetable.TimetableStore
import com.waktu.app.data.timetable.annualPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HomeViewModelTest {
    private val zone = PrayerZones.byCode("PRK02")!!

    @Test
    fun `midnight rollover updates today and observed day without recreating view model`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val clock = SchedulerClock(testScheduler, Instant.parse("2026-06-01T15:59:50Z"))
        val viewModel = createViewModel(clock)
        try {
            runCurrent()

            assertEquals(LocalDate.of(2026, 6, 1), viewModel.state.value.today)
            assertEquals(LocalDate.of(2026, 6, 1), viewModel.state.value.day?.date)

            advanceTimeBy(10_001)
            runCurrent()

            assertEquals(LocalDate.of(2026, 6, 2), viewModel.state.value.today)
            assertEquals(LocalDate.of(2026, 6, 2), viewModel.state.value.day?.date)
        } finally {
            viewModel.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `resume after Malaysia midnight updates today and observed day`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val clock = MutableClock(Instant.parse("2026-06-01T15:59:50Z"))
        val viewModel = createViewModel(clock)
        try {
            runCurrent()
            assertEquals(LocalDate.of(2026, 6, 1), viewModel.state.value.day?.date)

            clock.now = Instant.parse("2026-06-01T16:00:05Z")
            viewModel.onResume()
            runCurrent()

            assertEquals(LocalDate.of(2026, 6, 2), viewModel.state.value.today)
            assertEquals(LocalDate.of(2026, 6, 2), viewModel.state.value.day?.date)
        } finally {
            viewModel.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `partial year refresh shows stored current day and coverage warning`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val clock = MutableClock(Instant.parse("2026-12-20T02:00:00Z"))
        val store = FakeHomeStore()
        val remote = object : TimetableRemote {
            override suspend fun fetch(zone: String, start: LocalDate, end: LocalDate): String {
                if (start.year == 2027) throw IOException("not published")
                return annualPayload(start.year, zone = zone)
            }
        }
        val repository = TimetableRepository(remote, store, clock)
        val viewModel = HomeViewModel(repository, FakeZoneStore(zone), clock)
        try {
            runCurrent()

            val state = viewModel.state.value
            assertEquals(LocalDate.of(2026, 12, 20), state.day?.date)
            assertNotNull(state.warningMessage)
            assertTrue(state.warningMessage.orEmpty().contains("2027"))
            assertNull(state.errorMessage)
        } finally {
            viewModel.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun createViewModel(clock: Clock): HomeViewModel {
        val store = FakeHomeStore()
        val remote = object : TimetableRemote {
            override suspend fun fetch(zone: String, start: LocalDate, end: LocalDate): String =
                annualPayload(start.year, zone = zone)
        }
        val repository = TimetableRepository(remote, store, clock)
        return HomeViewModel(repository, FakeZoneStore(zone), clock)
    }

    private class SchedulerClock(
        private val scheduler: TestCoroutineScheduler,
        private val base: Instant,
    ) : Clock() {
        override fun getZone(): ZoneId = MalaysiaTime.zone
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = base.plusMillis(scheduler.currentTime)
    }

    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = MalaysiaTime.zone
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }

    private class FakeZoneStore(initial: PrayerZone) : ZoneSelectionStore {
        private val zone = MutableStateFlow(initial)
        private val explicit = MutableStateFlow(false)

        override val selectedZone: Flow<PrayerZone> = zone
        override val hasExplicitSelection: Flow<Boolean> = explicit

        override suspend fun current(): PrayerZone = zone.value

        override suspend fun isExplicitlySelected(): Boolean = explicit.value

        override suspend fun set(zoneCode: String) {
            zone.value = PrayerZones.byCode(zoneCode)
                ?: throw IllegalArgumentException("Zon tidak sah: $zoneCode")
            explicit.value = true
        }
    }

    private class FakeHomeStore(
        initial: List<PrayerDay> = emptyList(),
    ) : TimetableStore {
        private val days = MutableStateFlow(initial)

        override fun observeDay(zone: String, date: LocalDate): Flow<PrayerDay?> =
            days.map { all -> all.firstOrNull { it.zoneCode == zone && it.date == date } }

        override fun observeRange(
            zone: String,
            start: LocalDate,
            end: LocalDate,
        ): Flow<List<PrayerDay>> = days.map { all ->
            all.filter { it.zoneCode == zone && !it.date.isBefore(start) && !it.date.isAfter(end) }
        }

        override suspend fun getRange(
            zone: String,
            start: LocalDate,
            end: LocalDate,
        ): List<PrayerDay> = days.value.filter {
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
        }
    }
}
