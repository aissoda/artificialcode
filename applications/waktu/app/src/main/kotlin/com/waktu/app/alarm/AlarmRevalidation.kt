package com.waktu.app.alarm

import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.PrayerDay
import java.time.LocalDateTime
import java.time.ZoneId

/** Re-checks a fired reminder against the latest verified timetable row before making a sound. */
object AlarmRevalidation {
    fun matches(
        alarm: ScheduledAlarm,
        cachedDay: PrayerDay,
        zoneId: ZoneId = MalaysiaTime.zone,
    ): Boolean {
        if (cachedDay.zoneCode != alarm.zoneCode) return false
        if (cachedDay.date != alarm.date) return false
        val officialTime = alarm.prayer.timeOf(cachedDay)
        if (officialTime != alarm.time) return false
        val officialTrigger = LocalDateTime.of(cachedDay.date, officialTime)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val expectedTrigger = officialTrigger - alarm.leadMinutes * 60_000L
        return expectedTrigger == alarm.triggerAtMillis
    }
}
