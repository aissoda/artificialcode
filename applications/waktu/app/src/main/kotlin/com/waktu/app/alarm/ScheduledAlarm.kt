package com.waktu.app.alarm

import java.time.LocalDate
import java.time.LocalTime

/**
 * One deterministic, dated reminder. [leadMinutes] is 0 for the prayer-time reminder and
 * positive for a pre-reminder. The key includes the kind/lead so a pre-reminder and the
 * prayer-time reminder are independent deliveries.
 */
data class ScheduledAlarm(
    val zoneCode: String,
    val date: LocalDate,
    val prayer: Prayer,
    val time: LocalTime,
    val triggerAtMillis: Long,
    val leadMinutes: Int = 0,
) {
    val key: String = encodeKey(zoneCode, date, prayer, leadMinutes)

    /**
     * Delivery claims use the canonical WKT-7 three-part key for prayer-time reminders so
     * existing installs cannot ring the same occurrence twice after the 4-part key upgrade.
     * Pre-reminders keep their kind-specific four-part key.
     */
    val deliveryKey: String = if (leadMinutes == 0) {
        "$zoneCode|$date|${prayer.code}"
    } else {
        key
    }

    fun encodeLedgerKey(): String = key

    companion object {
        fun encodeKey(
            zoneCode: String,
            date: LocalDate,
            prayer: Prayer,
            leadMinutes: Int = 0,
        ): String = "$zoneCode|$date|${prayer.code}|$leadMinutes"

        /** Accepts the WKT-7 three-part key as lead 0 so old alarms can still be cancelled. */
        fun parseLedgerKey(value: String): AlarmKey? {
            val parts = value.split('|')
            if (parts.size !in 3..4) return null
            val date = try {
                LocalDate.parse(parts[1])
            } catch (_: Exception) {
                return null
            }
            val prayer = Prayer.byCode(parts[2]) ?: return null
            if (parts[0].isBlank()) return null
            val lead = if (parts.size == 4) parts[3].toIntOrNull() ?: return null else 0
            if (lead !in 0..MAX_LEAD_MINUTES) return null
            return AlarmKey(parts[0], date, prayer, lead, legacy = parts.size == 3)
        }

        const val MAX_LEAD_MINUTES = 60
    }
}

data class AlarmKey(
    val zoneCode: String,
    val date: LocalDate,
    val prayer: Prayer,
    val leadMinutes: Int = 0,
    val legacy: Boolean = false,
) {
    val encoded: String = ScheduledAlarm.encodeKey(zoneCode, date, prayer, leadMinutes)
}
