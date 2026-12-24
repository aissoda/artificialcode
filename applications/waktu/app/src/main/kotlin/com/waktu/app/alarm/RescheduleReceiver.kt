package com.waktu.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.waktu.app.WaktuApplication
import kotlinx.coroutines.launch

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val pending = goAsync()
        val application = context.applicationContext as? WaktuApplication
        if (application == null) {
            pending.finish()
            return
        }
        application.container.appScope.launch {
            try {
                application.container.alarmCoordinator.syncNow()
            } catch (_: Exception) {
                // A later refresh, boot, or permission broadcast will reconcile again.
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            ACTION_EXACT_ALARM_PERMISSION_CHANGED,
            AlarmIntents.ACTION_HORIZON_REFILL,
        )

        // Hard-coded because the platform constant requires API 31 but the string is safe to filter.
        const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}
