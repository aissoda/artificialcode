package com.waktu.app.alarm

import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.preferences.ZoneSelectionStore
import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.TimetableRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate

data class AlarmState(
    val enabled: Boolean = false,
    val prayers: Set<Prayer> = Prayer.obligatory.toSet(),
    val zone: PrayerZone = PrayerZones.default,
    val explicitZone: Boolean = false,
    val capabilities: AlarmCapabilities = AlarmCapabilities(),
    val nextAlarm: ScheduledAlarm? = null,
    val scheduledCount: Int = 0,
    val missingDates: List<LocalDate> = emptyList(),
    val statusMessage: String? = null,
)

/**
 * Single writer for AlarmManager state. Only dates present in the verified cached timetable
 * are scheduled, only after an explicit zone selection, and the plan is reconciled against
 * a persisted ledger so zone changes, disabled prayers and permission loss cancel stale alarms.
 */
class AlarmCoordinator(
    private val scheduler: AlarmScheduler,
    private val ledger: AlarmLedger,
    private val repository: TimetableRepository,
    private val zoneStore: ZoneSelectionStore,
    private val settingsSource: AlarmSettingsSource,
    private val clock: Clock,
    private val appScope: CoroutineScope,
    private val capabilities: () -> AlarmCapabilities,
    private val zoneId: java.time.ZoneId = MalaysiaTime.zone,
    private val horizonDays: Int = AlarmPlanner.DEFAULT_HORIZON_DAYS,
) {
    private val mutex = Mutex()
    private val planner = AlarmPlanner(zoneId = zoneId, horizonDays = horizonDays)
    private val _state = MutableStateFlow(AlarmState())
    val state: StateFlow<AlarmState> = _state.asStateFlow()

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        appScope.launch {
            combine(
                zoneStore.selectedZone,
                zoneStore.hasExplicitSelection,
                settingsSource.settings,
            ) { zone, explicit, settings -> Triple(zone, explicit, settings) }
                .distinctUntilChanged()
                .collect { syncNow() }
        }
    }

    fun requestSync() {
        appScope.launch { syncNow() }
    }

    suspend fun syncNow() {
        mutex.withLock { reconcile() }
    }

    private suspend fun reconcile() {
        val zone = zoneStore.current()
        val explicit = zoneStore.isExplicitlySelected()
        val settings = settingsSource.current()
        val caps = capabilities()
        val previousKeys = ledger.read()

        suspend fun blocked(message: String) {
            scheduler.cancel(previousKeys)
            scheduler.cancelRefill()
            ledger.write(emptySet())
            _state.value = AlarmState(
                enabled = settings.enabled,
                prayers = settings.prayers,
                zone = zone,
                explicitZone = explicit,
                capabilities = caps,
                nextAlarm = null,
                scheduledCount = 0,
                missingDates = emptyList(),
                statusMessage = message,
            )
        }

        if (!settings.enabled) {
            blocked("Pengingat dimatikan.")
            return
        }
        if (!explicit) {
            blocked("Pilih zon di skrin utama dahulu sebelum pengingat dijadualkan.")
            return
        }
        if (!caps.exactAlarmAllowed) {
            blocked("Kebenaran alarm tepat diperlukan untuk menjadualkan pengingat.")
            return
        }
        if (!caps.notificationsAllowed) {
            blocked("Kebenaran pemberitahuan diperlukan untuk memaparkan dan menghentikan pengingat.")
            return
        }

        var targetKeys = emptySet<String>()
        try {
            val today = MalaysiaTime.today(clock)
            val dates = (0 until horizonDays).map { today.plusDays(it.toLong()) }
            val cached = repository.cachedRange(zone.code, dates.first(), dates.last())
            val cachedDates = cached.map { it.date }.toSet()
            val missing = dates.filterNot { it in cachedDates }
            val plan = planner.plan(zone.code, cached, settings, clock.instant())
            targetKeys = plan.map { it.key }.toSet()

            scheduler.cancel(previousKeys - targetKeys)
            val planScheduled = scheduler.schedule(plan)
            val refillScheduled = planScheduled &&
                scheduler.scheduleRefill(AlarmRefill.next(clock.instant(), zoneId))
            val scheduled = planScheduled && refillScheduled
            if (scheduled) {
                ledger.write(targetKeys)
            } else {
                scheduler.cancel(targetKeys)
                scheduler.cancelRefill()
                ledger.write(emptySet())
            }

            val status = when {
                !scheduled -> "Alarm tidak dapat dijadualkan. Semak kebenaran alarm tepat."
                missing.isNotEmpty() ->
                    "Liputan jadual belum lengkap untuk ${missing.size} hari. " +
                        "Hanya waktu yang telah disahkan dijadualkan."
                plan.isEmpty() -> "Tiada waktu solat akan datang dalam jadual tersimpan."
                else -> "Pengingat dijadualkan untuk ${plan.size} waktu solat."
            }
            _state.value = AlarmState(
                enabled = true,
                prayers = settings.prayers,
                zone = zone,
                explicitZone = true,
                capabilities = caps,
                nextAlarm = if (scheduled) plan.firstOrNull() else null,
                scheduledCount = if (scheduled) targetKeys.size else 0,
                missingDates = if (scheduled) missing else emptyList(),
                statusMessage = status,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // A failed reconcile must never leave stale or partially scheduled alarms behind.
            scheduler.cancel(previousKeys + targetKeys)
            scheduler.cancelRefill()
            ledger.write(emptySet())
            _state.value = AlarmState(
                enabled = settings.enabled,
                prayers = settings.prayers,
                zone = zone,
                explicitZone = explicit,
                capabilities = caps,
                nextAlarm = null,
                scheduledCount = 0,
                missingDates = emptyList(),
                statusMessage = "Gagal menjadualkan pengingat. Cuba lagi.",
            )
        }
    }
}
