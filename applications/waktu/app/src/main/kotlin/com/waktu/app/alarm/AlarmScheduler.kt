package com.waktu.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.waktu.app.MainActivity

interface AlarmScheduler {
    fun canScheduleExactAlarms(): Boolean

    fun schedule(alarms: List<ScheduledAlarm>): Boolean

    fun cancel(keys: Collection<String>)

    /** Schedules the daily offline horizon refill. */
    fun scheduleRefill(triggerAtMillis: Long): Boolean

    fun cancelRefill()
}

/**
 * Uses setAlarmClock: exact, shown by the system, and allowed to wake the device.
 * Every PendingIntent is derived deterministically from the alarm key, so scheduling
 * the same plan repeatedly replaces rather than duplicates alarms.
 */
class AlarmManagerScheduler(
    private val context: Context,
) : AlarmScheduler {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override fun canScheduleExactAlarms(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager?.canScheduleExactAlarms() == true

    override fun schedule(alarms: List<ScheduledAlarm>): Boolean {
        val manager = alarmManager ?: return false
        if (!canScheduleExactAlarms()) return false
        return try {
            alarms.forEach { alarm ->
                val pending = alarmIntent(alarm, PendingIntent.FLAG_UPDATE_CURRENT) ?: return false
                manager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(alarm.triggerAtMillis, showIntent(alarm)),
                    pending,
                )
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    override fun cancel(keys: Collection<String>) {
        val manager = alarmManager ?: return
        keys.forEach { key ->
            val parsed = ScheduledAlarm.parseLedgerKey(key) ?: return@forEach
            val alarm = ScheduledAlarm(
                zoneCode = parsed.zoneCode,
                date = parsed.date,
                prayer = parsed.prayer,
                time = parsed.date.atStartOfDay().toLocalTime(),
                triggerAtMillis = parsed.date.atStartOfDay(MalaysiaZone).toInstant().toEpochMilli(),
                leadMinutes = parsed.leadMinutes,
            )
            val pending = if (parsed.legacy) {
                legacyAlarmIntent(parsed, key, PendingIntent.FLAG_NO_CREATE)
            } else {
                alarmIntent(alarm, PendingIntent.FLAG_NO_CREATE)
            }
            if (pending != null) {
                manager.cancel(pending)
                pending.cancel()
            }
        }
    }

    /** Recreates the exact PendingIntent identity used by the pre-WKT-8 three-part key. */
    private fun legacyAlarmIntent(
        key: AlarmKey,
        rawKey: String,
        extraFlags: Int,
    ): PendingIntent? {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = AlarmIntents.ACTION_RING
            data = AlarmIntents.legacyAlarmUri(key.zoneCode, key.date, key.prayer)
        }
        val alarm = ScheduledAlarm(
            zoneCode = key.zoneCode,
            date = key.date,
            prayer = key.prayer,
            time = key.date.atStartOfDay().toLocalTime(),
            triggerAtMillis = key.date.atStartOfDay(MalaysiaZone).toInstant().toEpochMilli(),
        )
        AlarmIntents.putAlarm(intent, alarm)
        return PendingIntent.getBroadcast(
            context,
            rawKey.hashCode(),
            intent,
            extraFlags or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun alarmIntent(alarm: ScheduledAlarm, extraFlags: Int): PendingIntent? {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = AlarmIntents.ACTION_RING
            data = AlarmIntents.alarmUri(alarm)
        }
        AlarmIntents.putAlarm(intent, alarm)
        return PendingIntent.getBroadcast(
            context,
            alarm.key.hashCode(),
            intent,
            extraFlags or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun showIntent(alarm: ScheduledAlarm): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = AlarmIntents.ACTION_SHOW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            alarm.key.hashCode() + 2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override fun scheduleRefill(triggerAtMillis: Long): Boolean {
        val manager = alarmManager ?: return false
        if (!canScheduleExactAlarms()) return false
        val pending = refillIntent(PendingIntent.FLAG_UPDATE_CURRENT) ?: return false
        return try {
            // Daily maintenance does not need the alarm-clock UI; it still needs exact access.
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    override fun cancelRefill() {
        val manager = alarmManager ?: return
        val pending = refillIntent(PendingIntent.FLAG_NO_CREATE) ?: return
        manager.cancel(pending)
        pending.cancel()
    }

    private fun refillIntent(extraFlags: Int): PendingIntent? {
        val intent = Intent(context, RescheduleReceiver::class.java).apply {
            action = AlarmIntents.ACTION_HORIZON_REFILL
            data = Uri.Builder().scheme("waktu").authority("horizon-refill").build()
        }
        return PendingIntent.getBroadcast(
            context,
            REFILL_REQUEST_CODE,
            intent,
            extraFlags or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        val MalaysiaZone = java.time.ZoneId.of("Asia/Kuala_Lumpur")
        const val REFILL_REQUEST_CODE = 7010
    }
}
