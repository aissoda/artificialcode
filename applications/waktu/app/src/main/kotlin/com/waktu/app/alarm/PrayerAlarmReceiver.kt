package com.waktu.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmIntents.ACTION_RING) return
        val alarm = AlarmIntents.alarmFromIntent(intent) ?: return
        val service = Intent(context, PrayerAlarmService::class.java).apply {
            action = AlarmIntents.ACTION_RING
        }
        AlarmIntents.putAlarm(service, alarm)
        try {
            context.startForegroundService(service)
        } catch (_: RuntimeException) {
            // If the OS refuses the foreground start, there is nothing safe to ring.
        }
    }
}
