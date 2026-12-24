package com.waktu.app.data.timetable

import java.time.LocalDate
import java.time.temporal.ChronoUnit

object RefreshWindow {
    const val ROLLOVER_DAYS = 21L

    fun yearsFor(today: LocalDate): List<Int> {
        val endOfYear = LocalDate.of(today.year, 12, 31)
        return if (ChronoUnit.DAYS.between(today, endOfYear) < ROLLOVER_DAYS) {
            listOf(today.year, today.year + 1)
        } else {
            listOf(today.year)
        }
    }
}

object EsolatUrls {
    const val ORIGIN = "https://www.e-solat.gov.my/"
    const val BASE = "${ORIGIN}index.php"
    const val USER_AGENT = "Waktu/0.1 (Android; offline prayer timetable)"

    fun requestUrl(zone: String): String =
        "$BASE?r=esolatApi/takwimsolat&period=duration&zone=$zone"

    fun sourceUrl(zone: String, start: LocalDate, end: LocalDate): String =
        "${requestUrl(zone)}&datestart=$start&dateend=$end"
}
