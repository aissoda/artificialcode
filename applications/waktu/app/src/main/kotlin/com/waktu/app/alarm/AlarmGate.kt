package com.waktu.app.alarm

/** Final safety check before a fired alarm is allowed to make a sound. */
object AlarmGate {
    const val DEFAULT_TOLERANCE_MS = 15 * 60 * 1000L

    fun shouldRing(
        alarm: ScheduledAlarm,
        currentZoneCode: String,
        explicitSelection: Boolean,
        settings: AlarmSettings,
        nowMillis: Long,
        toleranceMs: Long = DEFAULT_TOLERANCE_MS,
    ): Boolean {
        if (!explicitSelection || !settings.enabled) return false
        if (alarm.zoneCode != currentZoneCode) return false
        if (settings.modeOf(alarm.prayer) == ReminderMode.OFF) return false
        if (alarm.leadMinutes !in 0..ScheduledAlarm.MAX_LEAD_MINUTES) return false
        if (alarm.leadMinutes > 0 && settings.leadOf(alarm.prayer) != alarm.leadMinutes) return false
        val elapsed = nowMillis - alarm.triggerAtMillis
        return elapsed in 0..toleranceMs
    }
}
