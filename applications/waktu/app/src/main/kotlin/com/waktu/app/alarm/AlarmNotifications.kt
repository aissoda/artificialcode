package com.waktu.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import com.waktu.app.R

object AlarmNotifications {
    const val CHANNEL_ID = "azan_alarm"
    const val NOTIFICATION_ID = 1001

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alarm_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.alarm_channel_description)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun buildPreparing(context: Context, reminder: ActiveReminder): Notification =
        baseBuilder(context, reminder)
            .setContentTitle(context.getString(R.string.alarm_preparing))
            .setContentText(
                context.getString(
                    R.string.alarm_preparing_area,
                    reminder.alarm.zoneCode,
                    formatTime(reminder.alarm),
                ),
            )
            .setOngoing(true)
            .build()

    fun buildRinging(context: Context, reminder: ActiveReminder): Notification {
        val content = contentIntent(context, reminder)
        val stop = stopIntent(context, reminder.alarm)
        val builder = baseBuilder(context, reminder)
            .setContentTitle(title(context, reminder))
            .setContentText(
                context.getString(
                    R.string.alarm_preparing_area,
                    reminder.alarm.zoneCode,
                    formatTime(reminder.alarm),
                ),
            )
            .setContentIntent(content)
            .setDeleteIntent(stop)
            .setOngoing(true)
            .addAction(stopAction(context, stop))
        if (!reminder.preview) builder.setFullScreenIntent(content, true)
        return builder.build()
    }

    fun buildAudioProblem(
        context: Context,
        reminder: ActiveReminder,
        message: String,
    ): Notification {
        val stop = stopIntent(context, reminder.alarm)
        return baseBuilder(context, reminder)
            .setContentTitle(context.getString(R.string.alarm_audio_problem))
            .setContentText(message)
            .setContentIntent(contentIntent(context, reminder))
            .setDeleteIntent(stop)
            .setOngoing(true)
            .addAction(stopAction(context, stop))
            .build()
    }

    private fun title(context: Context, reminder: ActiveReminder): String {
        val prayer = context.getString(reminder.alarm.prayer.labelRes)
        return when {
            reminder.preview -> context.getString(R.string.alarm_title_preview, prayer)
            reminder.alarm.leadMinutes > 0 -> context.getString(
                R.string.alarm_title_advance,
                prayer,
                reminder.alarm.leadMinutes,
            )
            // Azan mode and azan+vibrate share the same official-time title.
            reminder.mode == ReminderMode.FULL || reminder.mode == ReminderMode.AZAN ->
                context.getString(R.string.alarm_title_azan, prayer)
            reminder.mode == ReminderMode.SHORT ->
                context.getString(R.string.alarm_title_short, prayer)
            reminder.mode == ReminderMode.VIBRATE ->
                context.getString(R.string.alarm_title_vibrate, prayer)
            else -> context.getString(R.string.alarm_title_silent, prayer)
        }
    }

    private fun baseBuilder(context: Context, reminder: ActiveReminder): Notification.Builder =
        Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)

    private fun stopAction(context: Context, stop: PendingIntent): Notification.Action =
        Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_launcher_foreground),
            context.getString(R.string.alarm_stop_action),
            stop,
        ).build()

    private fun contentIntent(context: Context, reminder: ActiveReminder): PendingIntent {
        val intent = Intent(context, AlarmActivity::class.java).apply {
            action = AlarmIntents.ACTION_SHOW
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
            )
        }
        AlarmIntents.putReminder(intent, reminder)
        return PendingIntent.getActivity(
            context,
            reminder.alarm.key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun stopIntent(context: Context, alarm: ScheduledAlarm): PendingIntent {
        val intent = Intent(context, AlarmActionReceiver::class.java).apply {
            action = AlarmIntents.ACTION_STOP
            data = AlarmIntents.stopUri(alarm)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.key.hashCode() + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun formatTime(alarm: ScheduledAlarm): String =
        "%02d:%02d".format(alarm.time.hour, alarm.time.minute)
}
