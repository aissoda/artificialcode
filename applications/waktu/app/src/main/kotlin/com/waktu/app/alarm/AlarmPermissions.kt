package com.waktu.app.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build

data class AlarmCapabilities(
    val exactAlarmAllowed: Boolean = true,
    val fullScreenAllowed: Boolean = true,
    val notificationsAllowed: Boolean = true,
)

object AlarmPermissions {
    fun read(context: Context): AlarmCapabilities {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager?.canScheduleExactAlarms() == true
        val fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            notificationManager?.canUseFullScreenIntent() == true
        val notifications = notificationManager?.areNotificationsEnabled() == true
        return AlarmCapabilities(
            exactAlarmAllowed = exact,
            fullScreenAllowed = fullScreen,
            notificationsAllowed = notifications,
        )
    }
}
