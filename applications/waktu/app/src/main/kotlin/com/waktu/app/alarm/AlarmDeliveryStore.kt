package com.waktu.app.alarm

/** Persists one successful delivery claim per dated prayer occurrence. */
interface AlarmDeliveryStore {
    /**
     * Claims [alarm] for delivery. Returns true only for the first claim of this occurrence.
     * Implementations must make the check-and-insert atomic and durable.
     */
    suspend fun claim(alarm: ScheduledAlarm, nowMillis: Long): Boolean
}
