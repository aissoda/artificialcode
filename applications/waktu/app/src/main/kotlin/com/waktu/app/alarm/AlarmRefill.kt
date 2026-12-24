package com.waktu.app.alarm

import com.waktu.app.data.timetable.MalaysiaTime
import java.time.Instant
import java.time.ZoneId

/**
 * The daily maintenance alarm that extends the seven-day plan from the cached timetable.
 * It never fetches from the network and works while the app process is dead.
 */
object AlarmRefill {
    const val REFILL_HOUR = 0
    const val REFILL_MINUTE = 5

    fun next(now: Instant, zoneId: ZoneId = MalaysiaTime.zone): Long {
        val zoned = now.atZone(zoneId)
        var candidate = zoned.toLocalDate()
            .atTime(REFILL_HOUR, REFILL_MINUTE)
            .atZone(zoneId)
        if (!candidate.toInstant().isAfter(now)) {
            candidate = candidate.plusDays(1)
        }
        return candidate.toInstant().toEpochMilli()
    }
}
