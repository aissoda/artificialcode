package com.waktu.app.alarm

import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.PrayerDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Builds the exact list of dated reminder alarms that can be justified by the cached JAKIM
 * timetable. Missing dates are never filled with assumed times.
 */
class AlarmPlanner(
    private val zoneId: ZoneId = MalaysiaTime.zone,
    private val horizonDays: Int = DEFAULT_HORIZON_DAYS,
) {
    init {
        require(horizonDays in 1..MAX_HORIZON_DAYS) { "horizonDays must be between 1 and $MAX_HORIZON_DAYS" }
    }

    /** Compatibility overload for tests/callers that plan plain prayer-time alarms. */
    fun plan(
        zoneCode: String,
        days: List<PrayerDay>,
        prayers: Set<Prayer>,
        now: Instant,
    ): List<ScheduledAlarm> = plan(
        zoneCode = zoneCode,
        days = days,
        settings = AlarmSettings(enabled = true, prayers = prayers),
        now = now,
    )

    fun plan(
        zoneCode: String,
        days: List<PrayerDay>,
        settings: AlarmSettings,
        now: Instant,
    ): List<ScheduledAlarm> {
        val active = Prayer.entries.filter { settings.modeOf(it) != ReminderMode.OFF }
        if (active.isEmpty()) return emptyList()
        val today = now.atZone(zoneId).toLocalDate()
        val lastDate = today.plusDays((horizonDays - 1).toLong())
        val nowMillis = now.toEpochMilli()

        return days.asSequence()
            .filter { it.zoneCode == zoneCode }
            .filter { !it.date.isBefore(today) && !it.date.isAfter(lastDate) }
            .sortedBy { it.date }
            .flatMap { day ->
                active.asSequence().flatMap { prayer ->
                    val officialTime = prayer.timeOf(day)
                    val officialTrigger = LocalDateTime.of(day.date, officialTime)
                        .atZone(zoneId)
                        .toInstant()
                        .toEpochMilli()
                    val lead = settings.leadOf(prayer)
                    sequence {
                        if (officialTrigger > nowMillis) {
                            yield(
                                ScheduledAlarm(
                                    zoneCode = zoneCode,
                                    date = day.date,
                                    prayer = prayer,
                                    time = officialTime,
                                    triggerAtMillis = officialTrigger,
                                ),
                            )
                        }
                        if (lead > 0) {
                            val preTrigger = officialTrigger - lead * 60_000L
                            if (preTrigger > nowMillis) {
                                yield(
                                    ScheduledAlarm(
                                        zoneCode = zoneCode,
                                        date = day.date,
                                        prayer = prayer,
                                        time = officialTime,
                                        triggerAtMillis = preTrigger,
                                        leadMinutes = lead,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            .distinctBy { it.key }
            .sortedWith(compareBy<ScheduledAlarm>({ it.triggerAtMillis }, { it.key }))
            .toList()
    }

    fun dates(now: Instant): List<LocalDate> {
        val today = now.atZone(zoneId).toLocalDate()
        return (0 until horizonDays).map { today.plusDays(it.toLong()) }
    }

    companion object {
        const val DEFAULT_HORIZON_DAYS = 7
        const val MAX_HORIZON_DAYS = 7
    }
}
