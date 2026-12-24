package com.waktu.app.data.timetable

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class MonthStyle { MALAY, ENGLISH, ISO, NUMERIC }

internal fun annualPayload(
    year: Int,
    zone: String = "PRK02",
    monthStyle: MonthStyle = MonthStyle.MALAY,
    skip: LocalDate? = null,
    time: String = "06:10:00",
): String {
    val malayMonths = listOf(
        "Jan", "Feb", "Mac", "Apr", "Mei", "Jun",
        "Jul", "Ogos", "Sep", "Okt", "Nov", "Dis",
    )
    val englishMonths = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )
    val rows = generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }
        .takeWhile { it.year == year }
        .filter { it != skip }
        .map { date ->
            val formatted = when (monthStyle) {
                MonthStyle.MALAY -> "%02d-%s-%d".format(
                    date.dayOfMonth,
                    malayMonths[date.monthValue - 1],
                    date.year,
                )
                MonthStyle.ENGLISH -> date.format(
                    DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH),
                )
                MonthStyle.ISO -> date.toString()
                MonthStyle.NUMERIC -> date.format(DateTimeFormatter.ofPattern("d/M/yyyy"))
            }
            """{"hijri":"1447-01-01","date":"$formatted","day":"Monday","imsak":"05:56:00","fajr":"$time","syuruk":"07:20:00","dhuha":"07:35:00","dhuhr":"13:20:00","asr":"16:44:00","maghrib":"19:16:00","isha":"20:31:00"}"""
        }
        .joinToString(",")
    return """{"prayerTime":[$rows],"status":"OK!","zone":"$zone","periodType":"duration"}"""
}

internal fun payloadForDates(
    zone: String = "PRK02",
    dates: List<LocalDate>,
    time: String = "06:10:00",
): String {
    val rows = dates.joinToString(",") { date ->
        """{"hijri":"1447-01-01","date":"${date}","day":"Monday","imsak":"05:56:00","fajr":"$time","syuruk":"07:20:00","dhuha":"07:35:00","dhuhr":"13:20:00","asr":"16:44:00","maghrib":"19:16:00","isha":"20:31:00"}"""
    }
    return """{"prayerTime":[$rows],"status":"OK!","zone":"$zone","periodType":"duration"}"""
}
