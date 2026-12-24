package com.waktu.app.alarm

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmIntents.ACTION_STOP) return
        AlarmSession.set(null)
        context.stopService(Intent(context, PrayerAlarmService::class.java))
        context.getSystemService(NotificationManager::class.java)
            ?.cancel(AlarmNotifications.NOTIFICATION_ID)
    }
}
