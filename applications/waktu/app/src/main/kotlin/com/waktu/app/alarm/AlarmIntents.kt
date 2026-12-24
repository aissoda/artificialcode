package com.waktu.app.alarm

import android.content.Intent
import android.net.Uri
import java.time.LocalDate
import java.time.LocalTime

object AlarmIntents {
    const val ACTION_RING = "com.waktu.app.action.PRAYER_ALARM"
    const val ACTION_PREVIEW = "com.waktu.app.action.PREVIEW_PRAYER_ALARM"
    const val ACTION_STOP = "com.waktu.app.action.STOP_PRAYER_ALARM"
    const val ACTION_SHOW = "com.waktu.app.action.SHOW_PRAYER_ALARM"
    const val ACTION_HORIZON_REFILL = "com.waktu.app.action.HORIZON_REFILL"

    const val EXTRA_ZONE = "zone"
    const val EXTRA_DATE = "date"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_TIME = "time"
    const val EXTRA_TRIGGER = "trigger"
    const val EXTRA_LEAD_MINUTES = "lead_minutes"
    const val EXTRA_MODE = "reminder_mode"
    const val EXTRA_VOLUME = "preview_volume"
    const val EXTRA_SHORT_VIBRATION = "preview_short_vibration"
    const val EXTRA_PREVIEW = "preview"

    fun alarmUri(alarm: ScheduledAlarm): Uri {
        val base = "waktu://prayer-alarm/${Uri.encode(alarm.zoneCode)}/${alarm.date}/${alarm.prayer.code}"
        return Uri.parse(if (alarm.leadMinutes > 0) "$base/pre/${alarm.leadMinutes}" else base)
    }

    fun stopUri(alarm: ScheduledAlarm): Uri =
        Uri.parse("${alarmUri(alarm)}/stop")

    /** The pre-WKT-8 URI, used only to cancel alarms left in an upgraded user's ledger. */
    fun legacyAlarmUri(zoneCode: String, date: LocalDate, prayer: Prayer): Uri = Uri.parse(
        "waktu://prayer-alarm/${Uri.encode(zoneCode)}/$date/${prayer.code}",
    )

    fun putAlarm(intent: Intent, alarm: ScheduledAlarm): Intent = intent.apply {
        putExtra(EXTRA_ZONE, alarm.zoneCode)
        putExtra(EXTRA_DATE, alarm.date.toString())
        putExtra(EXTRA_PRAYER, alarm.prayer.code)
        putExtra(EXTRA_TIME, alarm.time.toString())
        putExtra(EXTRA_TRIGGER, alarm.triggerAtMillis)
        putExtra(EXTRA_LEAD_MINUTES, alarm.leadMinutes)
    }

    fun putReminder(intent: Intent, reminder: ActiveReminder): Intent = putAlarm(intent, reminder.alarm).apply {
        putExtra(EXTRA_MODE, reminder.mode.storageKey)
        putExtra(EXTRA_PREVIEW, reminder.preview)
    }

    fun reminderFromIntent(intent: Intent?): ActiveReminder? {
        val alarm = alarmFromIntent(intent) ?: return null
        val mode = ReminderMode.fromStored(intent?.getStringExtra(EXTRA_MODE))
        val preview = intent?.getBooleanExtra(EXTRA_PREVIEW, false) == true
        return ActiveReminder(alarm, mode, preview)
    }

    fun alarmFromIntent(intent: Intent?): ScheduledAlarm? {
        if (intent == null) return null
        val zone = intent.getStringExtra(EXTRA_ZONE) ?: return null
        val date = intent.getStringExtra(EXTRA_DATE)?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        } ?: return null
        val prayer = intent.getStringExtra(EXTRA_PRAYER)?.let(Prayer::byCode) ?: return null
        val time = intent.getStringExtra(EXTRA_TIME)?.let {
            runCatching { LocalTime.parse(it) }.getOrNull()
        } ?: return null
        val trigger = intent.getLongExtra(EXTRA_TRIGGER, -1L)
        if (trigger <= 0L) return null
        val lead = intent.getIntExtra(EXTRA_LEAD_MINUTES, 0)
        if (lead !in 0..ScheduledAlarm.MAX_LEAD_MINUTES) return null
        return ScheduledAlarm(zone, date, prayer, time, trigger, lead)
    }
}
