package com.waktu.app.alarm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class AlarmRevalidationTest {
    private val date = LocalDate.of(2026, 6, 1)
    private val time = LocalTime.of(13, 20)
    private val triggerMillis = Instant.parse("2026-06-01T05:20:00Z").toEpochMilli()
    private val alarm = ScheduledAlarm(
        zoneCode = "PRK02",
        date = date,
        prayer = Prayer.DHUHR,
        time = time,
        triggerAtMillis = triggerMillis,
    )
    private val cachedDay = alarmDay(date = date, dhuhr = time)

    @Test
    fun `latest cached official day with the same prayer time and trigger matches`() {
        assertTrue(AlarmRevalidation.matches(alarm, cachedDay))
    }

    @Test
    fun `a changed cached prayer time invalidates the old alarm`() {
        assertFalse(
            AlarmRevalidation.matches(
                alarm,
                cachedDay.copy(dhuhr = LocalTime.of(13, 25)),
            ),
        )
    }

    @Test
    fun `a trigger that does not correspond to the cached official time is rejected`() {
        assertFalse(
            AlarmRevalidation.matches(
                alarm.copy(triggerAtMillis = triggerMillis + 1),
                cachedDay,
            ),
        )
    }

    @Test
    fun `a cached row for another zone or date cannot validate this occurrence`() {
        assertFalse(AlarmRevalidation.matches(alarm, alarmDay(date = date, zone = "SGR01")))
        assertFalse(AlarmRevalidation.matches(alarm, alarmDay(date = date.plusDays(1))))
    }

    @Test
    fun `a pre-reminder validates against the same official prayer time minus its lead`() {
        val preAlarm = alarm.copy(
            triggerAtMillis = triggerMillis - 10 * 60_000L,
            leadMinutes = 10,
        )

        assertTrue(AlarmRevalidation.matches(preAlarm, cachedDay))
        assertFalse(
            AlarmRevalidation.matches(
                preAlarm.copy(triggerAtMillis = triggerMillis),
                cachedDay,
            ),
        )
    }
}
