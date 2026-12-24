package com.waktu.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AlarmPlannerTest {
    private val planner = AlarmPlanner()
    private val zoneId = ZoneId.of("Asia/Kuala_Lumpur")

    // 08:00 MYT on 1 June 2026: today's Subuh has passed, Zohor and later remain.
    private val now = Instant.parse("2026-06-01T00:00:00Z")
    private val today = LocalDate.of(2026, 6, 1)

    @Test
    fun `plans only future times inside the exact seven day horizon using Malaysia time`() {
        val days = alarmDays(today.minusDays(1), 12)

        val plan = planner.plan("PRK02", days, Prayer.obligatory.toSet(), now)

        // 1 June: Zohor, Asar, Maghrib, Isyak (Subuh passed) = 4, plus 6 full days x 5 = 30.
        assertEquals(34, plan.size)
        assertTrue(plan.none { it.date == today && it.prayer == Prayer.FAJR })
        assertTrue(plan.none { it.date == today.minusDays(1) })
        assertTrue(plan.none { it.date == today.plusDays(7) })
        assertTrue(plan.any { it.date == today.plusDays(6) })
        assertEquals(today, plan.first().date)
        assertEquals(Prayer.DHUHR, plan.first().prayer)
        assertEquals(
            Instant.parse("2026-06-01T05:20:00Z").toEpochMilli(),
            plan.first().triggerAtMillis,
        )
        assertEquals(plan.sortedWith(compareBy({ it.triggerAtMillis }, { it.key })), plan)
        assertEquals(plan.size, plan.map { it.key }.toSet().size)
    }

    @Test
    fun `enabled prayer subset excludes other prayers`() {
        val days = alarmDays(today, 10)

        val plan = planner.plan(
            "PRK02",
            days,
            setOf(Prayer.FAJR, Prayer.MAGHRIB),
            now,
        )

        assertEquals(13, plan.size) // today's Maghrib + 6 days x 2
        assertTrue(plan.all { it.prayer == Prayer.FAJR || it.prayer == Prayer.MAGHRIB })
        assertTrue(plan.none { it.date == today && it.prayer == Prayer.FAJR })
        assertEquals(
            Instant.parse("2026-06-01T11:16:00Z").toEpochMilli(),
            plan.first().triggerAtMillis,
        )
    }

    @Test
    fun `duplicate day rows and rows for another zone are ignored`() {
        val prkDay = alarmDay(today)
        val otherZoneDay = alarmDay(today, zone = "SGR01")
        val days = listOf(prkDay, prkDay, otherZoneDay) + alarmDays(today.plusDays(1), 1)

        val plan = planner.plan("PRK02", days, setOf(Prayer.DHUHR), now)

        assertEquals(2, plan.size)
        assertTrue(plan.all { it.zoneCode == "PRK02" && it.prayer == Prayer.DHUHR })
        assertTrue(plan.all { it.date == today || it.date == today.plusDays(1) })
        assertEquals("PRK02|2026-06-01|dhuhr|0", plan.first().key)
    }

    @Test
    fun `no enabled prayers plans nothing`() {
        val plan = planner.plan("PRK02", alarmDays(today, 10), emptySet(), now)

        assertTrue(plan.isEmpty())
        assertFalse(plan.any { it.zoneCode != "PRK02" })
    }

    @Test
    fun `optional kinds and pre-reminders produce independent keys and triggers`() {
        val settings = AlarmSettings(
            enabled = true,
            modes = Prayer.entries.associateWith { ReminderMode.OFF } + mapOf(
                Prayer.IMSAK to ReminderMode.SHORT,
                Prayer.DHUHR to ReminderMode.FULL,
            ),
            preReminderMinutes = mapOf(Prayer.DHUHR to 10),
        )

        val plan = planner.plan("PRK02", alarmDays(today, 2), settings, now)
        val pre = plan.first { it.prayer == Prayer.DHUHR && it.leadMinutes == 10 }
        val actual = plan.first { it.prayer == Prayer.DHUHR && it.leadMinutes == 0 }

        assertEquals("PRK02|2026-06-01|dhuhr|10", pre.key)
        assertEquals(LocalTime.of(13, 20), pre.time)
        assertEquals(actual.triggerAtMillis - 10 * 60_000L, pre.triggerAtMillis)
        assertTrue(plan.any { it.prayer == Prayer.IMSAK })
        assertTrue(plan.none { it.prayer == Prayer.SYURUK || it.prayer == Prayer.DHUHA })
    }

    @Test
    fun `dates helper lists the scheduled horizon`() {
        val dates = planner.dates(now)

        assertEquals(7, dates.size)
        assertEquals(today, dates.first())
        assertEquals(today.plusDays(6), dates.last())
        assertEquals(LocalTime.of(13, 20), Prayer.DHUHR.timeOf(alarmDay(today)))
        assertEquals(zoneId, ZoneId.of("Asia/Kuala_Lumpur"))
    }
}
