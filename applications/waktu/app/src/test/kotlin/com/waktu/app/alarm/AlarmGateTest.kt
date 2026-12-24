package com.waktu.app.alarm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class AlarmGateTest {
    private val triggerMillis = Instant.parse("2026-06-01T05:20:00Z").toEpochMilli()
    private val alarm = ScheduledAlarm(
        zoneCode = "PRK02",
        date = LocalDate.of(2026, 6, 1),
        prayer = Prayer.DHUHR,
        time = LocalTime.of(13, 20),
        triggerAtMillis = triggerMillis,
    )
    private val settings = AlarmSettings(enabled = true, prayers = Prayer.obligatory.toSet())

    @Test
    fun `rings at the trigger time and within tolerance`() {
        assertTrue(AlarmGate.shouldRing(alarm, "PRK02", true, settings, triggerMillis))
        assertTrue(
            AlarmGate.shouldRing(
                alarm,
                "PRK02",
                true,
                settings,
                triggerMillis + AlarmGate.DEFAULT_TOLERANCE_MS,
            ),
        )
    }

    @Test
    fun `rejects an alarm fired too early or too stale`() {
        assertFalse(AlarmGate.shouldRing(alarm, "PRK02", true, settings, triggerMillis - 1))
        assertFalse(
            AlarmGate.shouldRing(
                alarm,
                "PRK02",
                true,
                settings,
                triggerMillis + AlarmGate.DEFAULT_TOLERANCE_MS + 1,
            ),
        )
    }

    @Test
    fun `rejects stale alarms after zone change or without explicit selection`() {
        assertFalse(AlarmGate.shouldRing(alarm, "SGR01", true, settings, triggerMillis))
        assertFalse(AlarmGate.shouldRing(alarm, "PRK02", false, settings, triggerMillis))
        assertFalse(
            AlarmGate.shouldRing(alarm, "WLY01", false, settings, triggerMillis),
        )
    }

    @Test
    fun `rejects disabled master switch or disabled prayer`() {
        assertFalse(
            AlarmGate.shouldRing(alarm, "PRK02", true, settings.copy(enabled = false), triggerMillis),
        )
        assertFalse(
            AlarmGate.shouldRing(
                alarm,
                "PRK02",
                true,
                settings.copy(
                    modes = Prayer.entries.associateWith {
                        if (it == Prayer.FAJR) ReminderMode.FULL else ReminderMode.OFF
                    },
                ),
                triggerMillis,
            ),
        )
        assertFalse(
            AlarmGate.shouldRing(
                alarm,
                "PRK02",
                true,
                settings.copy(modes = Prayer.entries.associateWith { ReminderMode.OFF }),
                triggerMillis,
            ),
        )
    }

    @Test
    fun `pre-reminder requires the same configured lead and mode`() {
        val preAlarm = alarm.copy(
            triggerAtMillis = triggerMillis - 10 * 60_000L,
            leadMinutes = 10,
        )
        val withLead = settings.copy(preReminderMinutes = mapOf(Prayer.DHUHR to 10))

        assertTrue(
            AlarmGate.shouldRing(preAlarm, "PRK02", true, withLead, preAlarm.triggerAtMillis),
        )
        assertFalse(
            AlarmGate.shouldRing(
                preAlarm,
                "PRK02",
                true,
                settings.copy(preReminderMinutes = mapOf(Prayer.DHUHR to 5)),
                preAlarm.triggerAtMillis,
            ),
        )
        assertFalse(
            AlarmGate.shouldRing(
                preAlarm,
                "PRK02",
                true,
                withLead.copy(
                    modes = withLead.modes + (Prayer.DHUHR to ReminderMode.OFF),
                ),
                preAlarm.triggerAtMillis,
            ),
        )
    }
}
