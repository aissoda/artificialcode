package com.waktu.app.data.timetable

import com.waktu.app.alarm.Prayer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrayerCountdownTest {
    private val today = LocalDate.of(2026, 6, 1)
    private val malaysia = MalaysiaTime.zone

    private fun day(
        date: LocalDate,
        fajr: String = "05:45",
        dhuhr: String = "13:10",
        asr: String = "16:30",
        maghrib: String = "19:15",
        isha: String = "20:25",
    ) = PrayerDay(
        zoneCode = "PRK02",
        date = date,
        hijri = "15 Zulhijah 1447",
        imsak = LocalTime.parse("05:35"),
        fajr = LocalTime.parse(fajr),
        syuruk = LocalTime.parse("07:00"),
        dhuha = LocalTime.parse("07:20"),
        dhuhr = LocalTime.parse(dhuhr),
        asr = LocalTime.parse(asr),
        maghrib = LocalTime.parse(maghrib),
        isha = LocalTime.parse(isha),
        sourceUrl = "https://www.e-solat.gov.my/",
        fetchedAt = Instant.parse("2026-05-31T00:00:00Z"),
    )

    private fun millis(date: LocalDate, time: String): Long =
        date.atTime(LocalTime.parse(time)).atZone(malaysia).toInstant().toEpochMilli()

    @Test
    fun `next prayer is the first verified future time today`() {
        val next = PrayerCountdown.next(
            zoneCode = "PRK02",
            today = today,
            todayDay = day(today),
            tomorrowDay = day(today.plusDays(1)),
            nowMillis = millis(today, "12:00"),
        )

        assertEquals(Prayer.DHUHR, next?.prayer)
        assertEquals(millis(today, "13:10"), next?.triggerAtMillis)
    }

    @Test
    fun `after isyak it uses tomorrow fajr only when tomorrow is cached`() {
        val next = PrayerCountdown.next(
            zoneCode = "PRK02",
            today = today,
            todayDay = day(today),
            tomorrowDay = day(today.plusDays(1)),
            nowMillis = millis(today, "22:00"),
        )

        assertEquals(Prayer.FAJR, next?.prayer)
        assertEquals(today.plusDays(1), next?.date)
        assertEquals(millis(today.plusDays(1), "05:45"), next?.triggerAtMillis)

        assertNull(
            PrayerCountdown.next(
                zoneCode = "PRK02",
                today = today,
                todayDay = day(today),
                tomorrowDay = null,
                nowMillis = millis(today, "22:00"),
            ),
        )
    }

    @Test
    fun `foreign zone or date rows are never used`() {
        assertNull(
            PrayerCountdown.next(
                zoneCode = "PRK02",
                today = today,
                todayDay = day(today).copy(zoneCode = "SGR01"),
                tomorrowDay = day(today.plusDays(1)).copy(date = today),
                nowMillis = millis(today, "04:00"),
            ),
        )
    }

    @Test
    fun `countdown formatting clamps and rounds up incomplete seconds`() {
        assertEquals("00:00:01", PrayerCountdown.formatRemaining(1))
        assertEquals("01:01:01", PrayerCountdown.formatRemaining(3_661_000))
        assertEquals("00:00:00", PrayerCountdown.formatRemaining(-50))
    }
}
