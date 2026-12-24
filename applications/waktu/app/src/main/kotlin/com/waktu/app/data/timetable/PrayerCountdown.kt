package com.waktu.app.data.timetable

import com.waktu.app.alarm.Prayer
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class NextPrayer(
    val prayer: Prayer,
    val date: LocalDate,
    val time: LocalTime,
    val triggerAtMillis: Long,
)

/**
 * Counts down only to times present in verified cached JAKIM days. Missing days produce null
 * instead of an estimated time.
 */
object PrayerCountdown {
    fun next(
        zoneCode: String,
        today: LocalDate,
        todayDay: PrayerDay?,
        tomorrowDay: PrayerDay?,
        nowMillis: Long,
        zoneId: ZoneId = MalaysiaTime.zone,
    ): NextPrayer? {
        val candidates = buildList {
            todayDay?.takeIf { it.zoneCode == zoneCode && it.date == today }?.let { day ->
                Prayer.obligatory.forEach { prayer ->
                    val time = prayer.timeOf(day)
                    val trigger = day.date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
                    if (trigger > nowMillis) {
                        add(NextPrayer(prayer, day.date, time, trigger))
                    }
                }
            }
            if (isEmpty()) {
                tomorrowDay
                    ?.takeIf { it.zoneCode == zoneCode && it.date == today.plusDays(1) }
                    ?.let { day ->
                        val time = Prayer.FAJR.timeOf(day)
                        val trigger = day.date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
                        if (trigger > nowMillis) {
                            add(NextPrayer(Prayer.FAJR, day.date, time, trigger))
                        }
                    }
            }
        }
        return candidates.minByOrNull { it.triggerAtMillis }
    }

    fun formatRemaining(millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d:%02d".format(hours, minutes, seconds)
    }
}
