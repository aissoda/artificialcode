package com.waktu.app.alarm

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.waktu.app.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waktu.app.ui.WaktuTheme

class AlarmActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.waktu.app.data.preferences.AppLanguage.ensureDefault()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val initialReminder = AlarmIntents.reminderFromIntent(intent)
        setContent {
            WaktuTheme {
                val active by AlarmSession.active.collectAsStateWithLifecycle()
                var hadActiveSession by remember { mutableStateOf(false) }
                LaunchedEffect(active) {
                    if (active != null) {
                        hadActiveSession = true
                    } else if (hadActiveSession) {
                        finish()
                    }
                }
                val reminder = active ?: initialReminder
                if (reminder != null) {
                    AlarmRingScreen(reminder = reminder, onStop = ::stopRinging)
                }
            }
        }
    }

    private fun stopRinging() {
        AlarmSession.set(null)
        stopService(Intent(this, PrayerAlarmService::class.java))
        getSystemService(NotificationManager::class.java)
            ?.cancel(AlarmNotifications.NOTIFICATION_ID)
        finish()
    }
}

@Composable
private fun AlarmRingScreen(
    reminder: ActiveReminder,
    onStop: () -> Unit,
) {
    val alarm = reminder.alarm
    val heading = when {
        reminder.preview -> stringResource(R.string.alarm_preview_heading)
        alarm.leadMinutes > 0 -> stringResource(R.string.alarm_advance_heading, alarm.leadMinutes)
        reminder.mode == ReminderMode.FULL || reminder.mode == ReminderMode.AZAN ->
            stringResource(R.string.alarm_prayer_heading)
        else -> stringResource(R.string.alarm_reminder_heading)
    }
    BackHandler(onBack = onStop)
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 40.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(alarm.prayer.labelRes),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "%02d:%02d".format(alarm.time.hour, alarm.time.minute),
                style = MaterialTheme.typography.headlineLarge,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "${alarm.zoneCode} • ${alarm.date}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (reminder.preview) {
                    stringResource(R.string.alarm_preview_note, stringResource(reminder.mode.labelRes))
                } else {
                    stringResource(reminder.mode.labelRes)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))
            Button(
                onClick = onStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Text(
                    if (reminder.mode == ReminderMode.FULL || reminder.mode == ReminderMode.AZAN) {
                        stringResource(R.string.alarm_stop_azan)
                    } else {
                        stringResource(R.string.alarm_stop)
                    },
                )
            }
        }
    }
}
