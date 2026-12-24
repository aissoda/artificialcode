package com.waktu.app.alarm

import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.preferences.ZoneSelectionStore
import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.PrayerDay
import com.waktu.app.data.timetable.TimetableRemote
import com.waktu.app.data.timetable.TimetableRepository
import com.waktu.app.data.timetable.TimetableStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class AlarmCoordinatorTest {
    private val today = LocalDate.of(2026, 6, 1)

    @Test
    fun `explicit enabled zone schedules only future verified cached times`() = runTest {
        val f = Fixture(backgroundScope).apply {
            store.days.value = alarmDays(today, 7)
        }

        f.coordinator.syncNow()

        val state = f.coordinator.state.value
        assertEquals(34, f.scheduler.scheduledKeys.size)
        assertEquals(f.scheduler.scheduledKeys, f.ledger.keys)
        assertEquals(34, state.scheduledCount)
        assertEquals(Prayer.DHUHR, state.nextAlarm?.prayer)
        assertEquals(today, state.nextAlarm?.date)
        assertTrue(state.missingDates.isEmpty())
        assertTrue(state.explicitZone)
        assertEquals("PRK02", state.zone.code)
        assertTrue(state.statusMessage.orEmpty().contains("34"))
        assertEquals(AlarmRefill.next(NOW, MalaysiaTime.zone), f.scheduler.refillAtMillis)
    }

    @Test
    fun `default non explicit zone never creates an alarm and cancels old ones`() = runTest {
        val oldKey = "PRK02|$today|dhuhr"
        val f = Fixture(backgroundScope, initialZone = "WLY01", explicit = false).apply {
            ledger.keys = setOf(oldKey)
            scheduler.scheduledKeys += oldKey
            store.days.value = alarmDays(today, 10, zone = "WLY01")
        }

        f.coordinator.syncNow()

        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        assertTrue(f.ledger.keys.isEmpty())
        assertEquals(listOf(oldKey), f.scheduler.cancelled)
        assertNull(f.scheduler.refillAtMillis)
        assertTrue(f.scheduler.refillCancelled)
        val state = f.coordinator.state.value
        assertFalse(state.explicitZone)
        assertNull(state.nextAlarm)
        assertEquals(0, state.scheduledCount)
        assertTrue(state.statusMessage.orEmpty().contains("Pilih zon"))
    }

    @Test
    fun `partial scheduling failure cancels old and target alarms and clears the ledger`() = runTest {
        val oldKey = "PRK02|2026-05-31|dhuhr|0"
        val f = Fixture(backgroundScope).apply {
            store.days.value = alarmDays(today, 7)
            ledger.keys = setOf(oldKey)
            scheduler.scheduledKeys += oldKey
            scheduler.throwAfter = 1
        }

        f.coordinator.syncNow()

        assertTrue(f.ledger.keys.isEmpty())
        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        assertTrue(f.scheduler.cancelled.contains(oldKey))
        assertTrue(f.scheduler.cancelled.contains("PRK02|2026-06-01|dhuhr|0"))
        assertTrue(f.scheduler.refillCancelled)
        assertNull(f.coordinator.state.value.nextAlarm)
    }

    @Test
    fun `disabled master switch cancels the ledger`() = runTest {
        val oldKey = "PRK02|$today|dhuhr"
        val f = Fixture(backgroundScope).apply {
            settingsFlow.value = AlarmSettings(enabled = false)
            ledger.keys = setOf(oldKey)
            scheduler.scheduledKeys += oldKey
        }

        f.coordinator.syncNow()

        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        assertTrue(f.ledger.keys.isEmpty())
        assertNull(f.coordinator.state.value.nextAlarm)
    }

    @Test
    fun `missing exact alarm permission schedules nothing and reports it`() = runTest {
        val f = Fixture(backgroundScope).apply {
            capabilities = AlarmCapabilities(exactAlarmAllowed = false)
            store.days.value = alarmDays(today, 7)
        }

        f.coordinator.syncNow()

        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        assertTrue(f.ledger.keys.isEmpty())
        assertNull(f.coordinator.state.value.nextAlarm)
        assertTrue(f.coordinator.state.value.statusMessage.orEmpty().contains("alarm tepat"))
        assertTrue(f.scheduler.scheduledBatches.isEmpty())
    }

    @Test
    fun `denied notification permission schedules nothing so a ring can always be dismissed`() = runTest {
        val f = Fixture(backgroundScope).apply {
            capabilities = AlarmCapabilities(notificationsAllowed = false)
            store.days.value = alarmDays(today, 7)
        }

        f.coordinator.syncNow()

        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        assertTrue(f.ledger.keys.isEmpty())
        assertNull(f.coordinator.state.value.nextAlarm)
        assertFalse(f.coordinator.state.value.capabilities.notificationsAllowed)
        assertTrue(f.coordinator.state.value.statusMessage.orEmpty().contains("pemberitahuan"))
    }

    @Test
    fun `repeated sync is idempotent and does not accumulate duplicate alarms`() = runTest {
        val f = Fixture(backgroundScope).apply { store.days.value = alarmDays(today, 7) }

        f.coordinator.syncNow()
        val firstKeys = f.scheduler.scheduledKeys.toSet()
        f.coordinator.syncNow()
        f.coordinator.syncNow()

        assertEquals(34, f.scheduler.scheduledKeys.size)
        assertEquals(firstKeys, f.scheduler.scheduledKeys)
        assertEquals(34, f.ledger.keys.size)
        assertEquals(3, f.scheduler.scheduledBatches.size)
        assertEquals(34, f.scheduler.scheduledBatches.last().map { it.key }.toSet().size)
        assertEquals(3, f.scheduler.refillSchedules)
    }

    @Test
    fun `zone change cancels old zone alarms and only schedules new zone cached days`() = runTest {
        val f = Fixture(backgroundScope).apply { store.days.value = alarmDays(today, 7) }
        f.coordinator.syncNow()
        val oldKeys = f.ledger.keys.toSet()
        assertEquals(34, oldKeys.size)

        f.zones.setZone("SGR01", explicit = true)
        f.coordinator.syncNow()

        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        assertTrue(f.ledger.keys.isEmpty())
        assertTrue(f.scheduler.cancelled.containsAll(oldKeys))
        assertEquals(7, f.coordinator.state.value.missingDates.size)
        assertEquals("SGR01", f.coordinator.state.value.zone.code)
        assertNull(f.coordinator.state.value.nextAlarm)
        assertTrue(f.coordinator.state.value.statusMessage.orEmpty().contains("belum lengkap"))

        val selangorDays = alarmDays(today, 10, zone = "SGR01")
        f.store.days.value = f.store.days.value + selangorDays
        f.coordinator.syncNow()

        assertEquals(34, f.scheduler.scheduledKeys.size)
        assertTrue(f.scheduler.scheduledKeys.all { it.startsWith("SGR01|") })
        assertTrue(f.scheduler.scheduledKeys.none { it in oldKeys })
        assertTrue(f.ledger.keys.containsAll(f.scheduler.scheduledKeys))
    }

    @Test
    fun `disabling one prayer cancels its pending alarms and keeps the rest`() = runTest {
        val f = Fixture(backgroundScope).apply { store.days.value = alarmDays(today, 7) }
        f.coordinator.syncNow()
        val allKeys = f.ledger.keys.toSet()

        f.settingsFlow.value = AlarmSettings(enabled = true, prayers = setOf(Prayer.FAJR))
        f.coordinator.syncNow()

        // Today's Subuh is past; the next six days keep one alarm each.
        assertEquals(6, f.scheduler.scheduledKeys.size)
        assertTrue(f.scheduler.scheduledKeys.all { it.endsWith("|fajr|0") })
        assertEquals(6, f.ledger.keys.size)
        val removed = allKeys - f.ledger.keys
        assertEquals(28, removed.size)
        assertTrue(f.scheduler.cancelled.containsAll(removed))
    }

    @Test
    fun `partial cache schedules only cached dates and flags missing dates`() = runTest {
        val f = Fixture(backgroundScope).apply {
            store.days.value = alarmDays(today, 1)
        }

        f.coordinator.syncNow()

        val state = f.coordinator.state.value
        assertEquals(4, f.scheduler.scheduledKeys.size)
        assertEquals(Prayer.DHUHR, state.nextAlarm?.prayer)
        assertEquals((1..6).map { today.plusDays(it.toLong()) }, state.missingDates)
        assertTrue(state.statusMessage.orEmpty().contains("belum lengkap"))
        assertEquals(4, state.scheduledCount)
        assertTrue(f.scheduler.scheduledKeys.all { it.startsWith("PRK02|$today|") })
    }

    @Test
    fun `schedule failure cancels targets and reports no next alarm`() = runTest {
        val f = Fixture(backgroundScope).apply {
            store.days.value = alarmDays(today, 7)
            scheduler.failNext = true
        }

        f.coordinator.syncNow()

        assertTrue(f.ledger.keys.isEmpty())
        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        val state = f.coordinator.state.value
        assertNull(state.nextAlarm)
        assertEquals(0, state.scheduledCount)
        assertNotNull(state.statusMessage)
        assertTrue(state.statusMessage.orEmpty().contains("tidak dapat dijadualkan"))
    }

    @Test
    fun `process restart refills the seven day horizon offline from cache`() = runTest {
        val f = Fixture(backgroundScope).apply { store.days.value = alarmDays(today, 7) }
        f.coordinator.syncNow()
        assertEquals(34, f.ledger.keys.size)

        // A new process has only the same Room cache and ledger; the fake remote always fails,
        // so this proves the refill path never depends on a network worker.
        val restarted = AlarmCoordinator(
            scheduler = f.scheduler,
            ledger = f.ledger,
            repository = f.repository,
            zoneStore = f.zones,
            settingsSource = object : AlarmSettingsSource {
                override val settings: Flow<AlarmSettings> = f.settingsFlow
                override suspend fun current(): AlarmSettings = f.settingsFlow.value
            },
            clock = Clock.fixed(NOW.plusSeconds(86_400), MalaysiaTime.zone),
            appScope = backgroundScope,
            capabilities = { f.capabilities },
        )
        restarted.syncNow()

        assertEquals(29, f.scheduler.scheduledKeys.size)
        assertTrue(
            f.scheduler.scheduledKeys.all { key ->
                val parsed = ScheduledAlarm.parseLedgerKey(key)
                parsed != null && !parsed.date.isBefore(today.plusDays(1))
            },
        )
        assertEquals(AlarmRefill.next(NOW.plusSeconds(86_400), MalaysiaTime.zone), f.scheduler.refillAtMillis)
        assertEquals(29, f.ledger.keys.size)
    }

    @Test
    fun `refill failure cancels alarms so the horizon cannot silently expire`() = runTest {
        val f = Fixture(backgroundScope).apply {
            store.days.value = alarmDays(today, 7)
            scheduler.failRefill = true
        }

        f.coordinator.syncNow()

        assertTrue(f.ledger.keys.isEmpty())
        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        assertTrue(f.scheduler.refillCancelled)
        val state = f.coordinator.state.value
        assertNull(state.nextAlarm)
        assertEquals(0, state.scheduledCount)
        assertTrue(state.statusMessage.orEmpty().contains("tidak dapat dijadualkan"))
    }

    @Test
    fun `empty prayer selection cancels everything without inventing times`() = runTest {
        val f = Fixture(backgroundScope).apply { store.days.value = alarmDays(today, 7) }
        f.coordinator.syncNow()
        val oldKeys = f.ledger.keys.toSet()

        f.settingsFlow.value = AlarmSettings(enabled = true, prayers = emptySet())
        f.coordinator.syncNow()

        assertTrue(f.scheduler.scheduledKeys.isEmpty())
        assertTrue(f.ledger.keys.isEmpty())
        assertTrue(f.scheduler.cancelled.containsAll(oldKeys))
        assertNull(f.coordinator.state.value.nextAlarm)
    }

    @Test
    fun `reconcile waits for the migration gate instead of cancelling on transient empty state`() = runTest {
        val oldKey = "PRK02|2026-05-31|dhuhr|0"
        val f = Fixture(backgroundScope).apply {
            store.days.value = alarmDays(today, 7)
            ledger.keys = setOf(oldKey)
            scheduler.scheduledKeys += oldKey
            zones.block()
        }

        val sync = async { f.coordinator.syncNow() }
        runCurrent()

        assertFalse(sync.isCompleted)
        assertEquals(setOf(oldKey), f.ledger.keys)
        assertTrue(f.scheduler.cancelled.isEmpty())
        assertFalse(f.scheduler.scheduledKeys.isEmpty())

        f.zones.release()

        sync.await()
        assertTrue(f.ledger.keys.containsAll(f.scheduler.scheduledKeys))
        assertTrue(f.scheduler.scheduledKeys.size >= 34)
    }

    private inner class Fixture(
        scope: CoroutineScope,
        initialZone: String = "PRK02",
        explicit: Boolean = true,
    ) {
        val store = FakeAlarmStore()
        val zones = FakeZoneStore(PrayerZones.byCode(initialZone)!!, explicit)
        val settingsFlow = MutableStateFlow(AlarmSettings(enabled = true))
        val ledger = FakeLedger()
        val scheduler = FakeScheduler()
        var capabilities = AlarmCapabilities()
        val remote = object : TimetableRemote {
            override suspend fun fetch(zone: String, start: LocalDate, end: LocalDate): String =
                error("network must not be used by alarm planning")
        }
        val repository = TimetableRepository(remote, store, Clock.fixed(NOW, MalaysiaTime.zone))
        val coordinator = AlarmCoordinator(
            scheduler = scheduler,
            ledger = ledger,
            repository = repository,
            zoneStore = zones,
            settingsSource = object : AlarmSettingsSource {
                override val settings: Flow<AlarmSettings> = settingsFlow
                override suspend fun current(): AlarmSettings = settingsFlow.value
            },
            clock = Clock.fixed(NOW, MalaysiaTime.zone),
            appScope = scope,
            capabilities = { capabilities },
        )
    }

    private class FakeZoneStore(
        initial: PrayerZone,
        explicit: Boolean,
    ) : ZoneSelectionStore {
        private val zoneFlow = MutableStateFlow(initial)
        private val explicitFlow = MutableStateFlow(explicit)
        private var gate: CompletableDeferred<Unit>? = null

        override val selectedZone: Flow<PrayerZone> = zoneFlow
        override val hasExplicitSelection: Flow<Boolean> = explicitFlow

        fun block() {
            gate = CompletableDeferred()
        }

        fun release() {
            gate?.complete(Unit)
            gate = null
        }

        fun setZone(code: String, explicit: Boolean) {
            zoneFlow.value = PrayerZones.byCode(code)!!
            explicitFlow.value = explicit
        }

        override suspend fun current(): PrayerZone {
            gate?.await()
            return zoneFlow.value
        }

        override suspend fun isExplicitlySelected(): Boolean {
            gate?.await()
            return explicitFlow.value
        }

        override suspend fun set(zoneCode: String) {
            setZone(zoneCode, explicit = true)
        }
    }

    private class FakeLedger(initial: Set<String> = emptySet()) : AlarmLedger {
        var keys: Set<String> = initial
        override fun read(): Set<String> = keys
        override fun write(keys: Set<String>) {
            this.keys = keys.toSet()
        }
    }

    private class FakeScheduler : AlarmScheduler {
        val scheduledKeys = mutableSetOf<String>()
        val scheduledBatches = mutableListOf<List<ScheduledAlarm>>()
        val cancelled = mutableListOf<String>()
        var refillAtMillis: Long? = null
        var refillSchedules = 0
        var refillCancelled = false
        var failNext = false
        var failRefill = false
        var throwAfter: Int? = null

        override fun canScheduleExactAlarms(): Boolean = true

        override fun schedule(alarms: List<ScheduledAlarm>): Boolean {
            if (failNext) {
                failNext = false
                return false
            }
            alarms.forEachIndexed { index, alarm ->
                if (throwAfter == index) {
                    throwAfter = null
                    throw IllegalStateException("partial scheduling failure")
                }
                scheduledKeys += alarm.key
            }
            scheduledBatches += alarms
            return true
        }

        override fun cancel(keys: Collection<String>) {
            cancelled += keys
            scheduledKeys -= keys.toSet()
        }

        override fun scheduleRefill(triggerAtMillis: Long): Boolean {
            if (failRefill) return false
            refillAtMillis = triggerAtMillis
            refillSchedules += 1
            return true
        }

        override fun cancelRefill() {
            refillAtMillis = null
            refillCancelled = true
        }
    }

    private class FakeAlarmStore : TimetableStore {
        val days = MutableStateFlow<List<PrayerDay>>(emptyList())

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
            val retained = this.days.value.filterNot {
                it.zoneCode == zone && !it.date.isBefore(start) && !it.date.isAfter(end)
            }
            this.days.value = retained + days
        }
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-06-01T00:00:00Z")
    }
}
