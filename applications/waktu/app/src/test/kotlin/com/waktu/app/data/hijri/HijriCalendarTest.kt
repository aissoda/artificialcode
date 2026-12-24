package com.waktu.app.data.hijri

import com.waktu.app.data.timetable.PrayerDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class HijriCalendarTest {
    private fun day(date: LocalDate, hijri: String, zone: String = "PRK02") = PrayerDay(
        zoneCode = zone,
        date = date,
        hijri = hijri,
        imsak = LocalTime.of(6, 0),
        fajr = LocalTime.of(6, 10),
        syuruk = LocalTime.of(7, 20),
        dhuha = LocalTime.of(7, 35),
        dhuhr = LocalTime.of(13, 20),
        asr = LocalTime.of(16, 40),
        maghrib = LocalTime.of(19, 10),
        isha = LocalTime.of(20, 30),
        sourceUrl = "https://example.invalid",
        fetchedAt = Instant.EPOCH,
    )

    private fun monthDays(
        start: LocalDate,
        hijriYear: Int,
        hijriMonth: Int,
        count: Int,
        zone: String = "PRK02",
    ): List<PrayerDay> = (1..count).map { index ->
        day(start.plusDays((index - 1).toLong()), "$hijriYear-${hijriMonth.toString().padStart(2, '0')}-${index.toString().padStart(2, '0')}", zone)
    }

    @Test
    fun parsesOnlyValidJakimHijriStrings() {
        assertEquals(HijriDate(1447, 9, 15), HijriCalendar.parse("1447-09-15"))
        assertEquals(HijriDate(1448, 1, 1), HijriCalendar.parse(" 1448-1-1 "))
        assertNull(HijriCalendar.parse("1447-13-01"))
        assertNull(HijriCalendar.parse("1447-00-01"))
        assertNull(HijriCalendar.parse("1447-09-31"))
        assertNull(HijriCalendar.parse("1447-09-00"))
        assertNull(HijriCalendar.parse("1447/09/15"))
        assertNull(HijriCalendar.parse("not-a-date"))
    }

    @Test
    fun buildsCompleteGridFromCachedRowsOnly() {
        // 2026-01-04 is a Sunday.
        val ramadan = monthDays(LocalDate.of(2026, 1, 4), 1447, 9, 30)
        val shawwal = day(LocalDate.of(2026, 2, 3), "1447-10-01")
        val view = HijriCalendar.buildMonth(ramadan + shawwal, "PRK02", HijriMonthRef(1447, 9))!!

        assertEquals("Ramadan 1447", view.label)
        assertEquals(30, view.dayCount)
        assertEquals(5, view.weeks.size)
        assertTrue(view.isComplete)
        assertTrue(view.missingInternalDates.isEmpty())
        assertFalse(view.hasDuplicateOrGap)
        assertEquals(HijriCell(1, LocalDate.of(2026, 1, 4)), view.weeks[0][0])
        assertEquals(HijriCell(30, LocalDate.of(2026, 2, 2)), view.weeks[4][1])
        assertNull(view.weeks[4][2])
        assertNull(view.weeks[4][6])
        assertEquals(30, view.weeks.flatten().count { it != null })
        assertTrue(view.weeks.all { it.size == 7 })
    }

    @Test
    fun missingCachedDateIsReportedAndNeverFilled() {
        val all = monthDays(LocalDate.of(2026, 1, 4), 1447, 9, 30)
        val withGap = all.filterNot { it.hijri == "1447-09-11" }
        val view = HijriCalendar.buildMonth(withGap, "PRK02", HijriMonthRef(1447, 9))!!

        assertEquals(29, view.dayCount)
        assertFalse(view.isComplete)
        assertEquals(listOf(LocalDate.of(2026, 1, 14)), view.missingInternalDates)
        assertTrue(view.hasDuplicateOrGap)
        assertFalse(view.weeks.flatten().filterNotNull().any { it.hijriDay == 11 })
        assertTrue(HijriCalendar.availableMonths(withGap, "PRK02").contains(HijriMonthRef(1447, 9)))
    }

    @Test
    fun partialBoundaryMonthIsNotClaimedComplete() {
        val all = monthDays(LocalDate.of(2026, 1, 4), 1447, 9, 30)
        val partial = all.drop(4).dropLast(2) // hari 5..28
        val view = HijriCalendar.buildMonth(partial, "PRK02", HijriMonthRef(1447, 9))!!

        assertEquals(24, view.dayCount)
        assertFalse(view.isComplete)
        assertEquals(HijriCell(5, LocalDate.of(2026, 1, 8)), view.weeks[0][4])
        assertFalse(view.hasDuplicateOrGap)
    }

    @Test
    fun twentyNineDayMonthIsCompleteWhenNextMonthFollows() {
        val month = monthDays(LocalDate.of(2026, 1, 5), 1447, 10, 29)
        val next = day(LocalDate.of(2026, 2, 3), "1447-11-01")
        val view = HijriCalendar.buildMonth(month + next, "PRK02", HijriMonthRef(1447, 10))!!

        assertEquals(29, view.dayCount)
        assertTrue(view.isComplete)
        assertFalse(view.hasDuplicateOrGap)
        assertEquals(5, view.weeks.size)
        assertEquals(HijriCell(1, LocalDate.of(2026, 1, 5)), view.weeks[0][1])
    }

    @Test
    fun availableMonthsAreSortedDistinctAndZoneScoped() {
        val rows = listOf(
            day(LocalDate.of(2026, 1, 4), "1447-10-01", "SGR01"),
            day(LocalDate.of(2026, 1, 5), "1447-09-15", "SGR01"),
            day(LocalDate.of(2026, 1, 6), "1447-09-16", "SGR01"),
            day(LocalDate.of(2026, 1, 7), "1448-01-01", "PRK02"),
            day(LocalDate.of(2026, 1, 8), "bad", "SGR01"),
        )
        assertEquals(
            listOf(HijriMonthRef(1447, 9), HijriMonthRef(1447, 10)),
            HijriCalendar.availableMonths(rows, "SGR01"),
        )
        assertEquals(listOf(HijriMonthRef(1448, 1)), HijriCalendar.availableMonths(rows, "PRK02"))
        val partial = HijriCalendar.buildMonth(rows, "SGR01", HijriMonthRef(1447, 10))!!
        assertFalse(partial.isComplete)
    }

    @Test
    fun duplicateHijriDayFlagsIncomplete() {
        val rows = monthDays(LocalDate.of(2026, 1, 4), 1447, 9, 10) +
            day(LocalDate.of(2026, 1, 20), "1447-09-05")
        val view = HijriCalendar.buildMonth(rows, "PRK02", HijriMonthRef(1447, 9))!!

        assertTrue(view.hasDuplicateOrGap)
        assertFalse(view.isComplete)
        assertTrue(view.missingInternalDates.isNotEmpty())
    }

    @Test
    fun rowsFromOtherZonesAreNotMixedIntoGrid() {
        val own = monthDays(LocalDate.of(2026, 1, 4), 1447, 9, 30, "PRK02")
        val foreign = monthDays(LocalDate.of(2026, 1, 4), 1447, 9, 30, "SGR01")
        val view = HijriCalendar.buildMonth(foreign + own, "PRK02", HijriMonthRef(1447, 9))!!

        assertEquals(30, view.dayCount)
        assertTrue(view.isComplete)
    }
}
