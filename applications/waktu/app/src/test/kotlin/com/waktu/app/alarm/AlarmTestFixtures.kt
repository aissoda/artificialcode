package com.waktu.app.alarm

import com.waktu.app.data.timetable.PrayerDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

internal fun alarmDay(
    date: LocalDate,
    zone: String = "PRK02",
    fajr: LocalTime = LocalTime.of(6, 10),
    dhuhr: LocalTime = LocalTime.of(13, 20),
    asr: LocalTime = LocalTime.of(16, 44),
    maghrib: LocalTime = LocalTime.of(19, 16),
    isha: LocalTime = LocalTime.of(20, 31),
): PrayerDay = PrayerDay(
    zoneCode = zone,
    date = date,
    hijri = "1447-12-15",
    imsak = LocalTime.of(5, 56),
    fajr = fajr,
    syuruk = LocalTime.of(7, 20),
    dhuha = LocalTime.of(7, 35),
    dhuhr = dhuhr,
    asr = asr,
    maghrib = maghrib,
    isha = isha,
    sourceUrl = "https://www.e-solat.gov.my/",
    fetchedAt = Instant.parse("2026-05-31T00:00:00Z"),
)

internal fun alarmDays(
    start: LocalDate,
    count: Int,
    zone: String = "PRK02",
): List<PrayerDay> = (0 until count).map { offset ->
    alarmDay(date = start.plusDays(offset.toLong()), zone = zone)
}
