package com.waktu.app.alarm

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.waktu.app.R
import com.waktu.app.WaktuApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Foreground media-playback service for a reminder. Full azan mode plays only the user's
 * explicitly chosen local recording; short mode uses a local notification sound. A stale
 * alarm is revalidated and claimed before any sound or vibration.
 */
class PrayerAlarmService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val validationMutex = Mutex()

    private var pendingKey: String? = null
    private var activeKey: String? = null
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val alarmAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val autoStop = Runnable { stopAlarmAndSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AlarmNotifications.createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            AlarmIntents.ACTION_RING -> startRealAlarm(intent)
            AlarmIntents.ACTION_PREVIEW -> startPreview(intent)
            AlarmIntents.ACTION_STOP -> stopAlarmAndSelf()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRealAlarm(intent: Intent) {
        val alarm = AlarmIntents.alarmFromIntent(intent)
        if (alarm == null) {
            stopSelf()
            return
        }
        if (alarm.key == activeKey || alarm.key == pendingKey) return
        if (activeKey != null) cleanupRinging()
        pendingKey = alarm.key
        startAsForeground(
            AlarmNotifications.buildPreparing(this, ActiveReminder(alarm, ReminderMode.SILENT)),
        )
        validateAndRing(alarm)
    }

    private fun startPreview(intent: Intent) {
        val alarm = AlarmIntents.alarmFromIntent(intent) ?: run {
            stopSelf()
            return
        }
        val mode = ReminderMode.fromStored(intent.getStringExtra(AlarmIntents.EXTRA_MODE))
        if (mode == ReminderMode.OFF) {
            stopSelf()
            return
        }
        if (activeKey != null) cleanupRinging()
        pendingKey = alarm.key
        startAsForeground(
            AlarmNotifications.buildPreparing(this, ActiveReminder(alarm, mode, preview = true)),
        )
        serviceScope.launch {
            validationMutex.withLock {
                if (pendingKey == alarm.key) {
                    pendingKey = null
                    val options = ReminderOptions(
                        mode,
                        volume = intent.getIntExtra(AlarmIntents.EXTRA_VOLUME, 100).coerceIn(0, 100),
                        shortVibration = intent.getBooleanExtra(AlarmIntents.EXTRA_SHORT_VIBRATION, true),
                    )
                    ring(ActiveReminder(alarm, mode, preview = true), options)
                }
            }
        }
    }

    private fun startAsForeground(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                AlarmNotifications.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(AlarmNotifications.NOTIFICATION_ID, notification)
        }
    }

    private fun validateAndRing(alarm: ScheduledAlarm) {
        serviceScope.launch {
            validationMutex.withLock { ringIfStillCurrent(alarm) }
        }
    }

    private suspend fun ringIfStillCurrent(alarm: ScheduledAlarm) {
        // A newer delivery can replace this one while validation is waiting on the mutex.
        if (pendingKey != alarm.key) return
        val container = (applicationContext as WaktuApplication).container
        val notificationsVisible =
            getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true
        val settings = try {
            container.alarmSettingsStore.current()
        } catch (_: Exception) {
            null
        }
        val mode = settings?.modeOf(alarm.prayer) ?: ReminderMode.OFF
        val cachedDay = try {
            container.timetableRepository
                .cachedRange(alarm.zoneCode, alarm.date, alarm.date)
                .firstOrNull { it.zoneCode == alarm.zoneCode && it.date == alarm.date }
        } catch (_: Exception) {
            null
        }
        val matchesLatestTimetable = cachedDay != null &&
            AlarmRevalidation.matches(alarm, cachedDay)
        val gateOpen = settings != null && try {
            AlarmGate.shouldRing(
                alarm = alarm,
                currentZoneCode = container.selectedZoneStore.current().code,
                explicitSelection = container.selectedZoneStore.isExplicitlySelected(),
                settings = settings,
                nowMillis = container.clock.millis(),
            )
        } catch (_: Exception) {
            false
        }
        val allowed = notificationsVisible && matchesLatestTimetable && gateOpen && mode != ReminderMode.OFF
        if (!allowed) {
            // Do not stop the service if a newer alarm is already pending.
            if (pendingKey == alarm.key) {
                pendingKey = null
                container.alarmCoordinator.requestSync()
                stopAlarmAndSelf()
            }
            return
        }
        if (pendingKey != alarm.key) return
        // Claim before any sound: duplicate deliveries of this occurrence must never ring.
        val claimed = try {
            container.alarmDeliveryStore.claim(alarm, container.clock.millis())
        } catch (_: Exception) {
            false
        }
        // A mute, edit or stop can arrive while the Room claim is in flight.
        val latest = if (claimed) runCatching { container.alarmSettingsStore.current() }.getOrNull() else null
        val latestZone = if (claimed) {
            runCatching { container.selectedZoneStore.current().code }.getOrNull()
        } else {
            null
        }
        val latestExplicit = if (claimed) {
            runCatching { container.selectedZoneStore.isExplicitlySelected() }.getOrDefault(false)
        } else {
            false
        }
        if (pendingKey != alarm.key) return
        pendingKey = null
        if (latest == null || latestZone == null || !AlarmGate.shouldRing(
                alarm, latestZone, latestExplicit, latest, container.clock.millis(),
            )
        ) {
            stopAlarmAndSelf()
            return
        }
        val options = latest.options(alarm.prayer)
        ring(ActiveReminder(alarm, options.mode), options)
        container.alarmCoordinator.requestSync()
    }

    private suspend fun ring(reminder: ActiveReminder, options: ReminderOptions) {
        val container = (applicationContext as WaktuApplication).container
        activeKey = reminder.alarm.key
        AlarmSession.set(reminder)
        // Advance alerts are notification-only. The selected mode applies at the official time.
        if (reminder.alarm.leadMinutes > 0) {
            getSystemService(NotificationManager::class.java)?.notify(
                AlarmNotifications.NOTIFICATION_ID,
                AlarmNotifications.buildRinging(this, reminder),
            )
            handler.removeCallbacks(autoStop)
            handler.postDelayed(autoStop, AUTO_STOP_MILLIS)
            return
        }
        if (options.playsSound) {
            if (reminder.mode == ReminderMode.SHORT) {
                if (requestAudioFocus()) {
                    player = createShortPlayer()
                    startPlayer(looping = false, options.volume)
                }
            } else {
                val audio = try {
                    container.azanAudioStore.currentFor(reminder.alarm.prayer)
                } catch (_: Exception) {
                    null
                }
                if (activeKey != reminder.alarm.key) return
                if (audio?.hasPlayableAudio != true) {
                    if (options.vibrate) vibrate()
                    postAudioProblem(
                        reminder,
                        audio?.message ?: "Rakaman azan tempatan tidak tersedia. Pilih semula fail.",
                    )
                    return
                }
                if (requestAudioFocus()) {
                    player = createFullPlayer(audio.selection.uri.orEmpty())
                    if (player == null) {
                        abandonAudioFocus()
                        if (options.vibrate) vibrate()
                        postAudioProblem(
                            reminder,
                            "Rakaman azan tidak dapat dibuka. Pilih semula fail.",
                        )
                        return
                    }
                    startPlayer(looping = true, options.volume)
                }
            }
        }
        if (options.vibrate) vibrate()
        getSystemService(NotificationManager::class.java)?.notify(
            AlarmNotifications.NOTIFICATION_ID,
            AlarmNotifications.buildRinging(this, reminder),
        )
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, AUTO_STOP_MILLIS)
    }

    private fun startPlayer(looping: Boolean, volume: Int) {
        val media = player ?: return
        try {
            media.setVolume(volume / 100f, volume / 100f)
            media.isLooping = looping
            media.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            if (!media.isPlaying) media.start()
        } catch (_: RuntimeException) {
            releasePlayer()
        }
    }

    private fun postAudioProblem(reminder: ActiveReminder, message: String) {
        getSystemService(NotificationManager::class.java)?.notify(
            AlarmNotifications.NOTIFICATION_ID,
            AlarmNotifications.buildAudioProblem(this, reminder, message),
        )
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, AUTO_STOP_MILLIS)
    }

    private fun createFullPlayer(rawUri: String): MediaPlayer? {
        if (rawUri.isBlank()) return null
        return try {
            MediaPlayer().apply {
                setAudioAttributes(alarmAttributes)
                setDataSource(this@PrayerAlarmService, Uri.parse(rawUri))
                prepare()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun createShortPlayer(): MediaPlayer? = try {
        val notification = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val media = notification?.let(::createPlayerFromUri)
        media ?: createPlayerFromUri(
            Uri.parse("android.resource://$packageName/${R.raw.azan_chime}"),
        )
    } catch (_: RuntimeException) {
        null
    }

    private fun createPlayerFromUri(uri: Uri): MediaPlayer? = try {
        MediaPlayer().apply {
            setAudioAttributes(alarmAttributes)
            setDataSource(this@PrayerAlarmService, uri)
            prepare()
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Requests transient alarm audio focus without trying to change the user's DND policy.
     * USAGE_ALARM keeps the OS's normal alarm/DND routing; focus only avoids fighting
     * another player while this reminder is active.
     */
    private fun requestAudioFocus(): Boolean {
        return try {
            val manager = getSystemService(AudioManager::class.java) ?: return false
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(alarmAttributes)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            if (manager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                return false
            }
            audioManager = manager
            audioFocusRequest = request
            true
        } catch (_: RuntimeException) {
            audioManager = null
            audioFocusRequest = null
            false
        }
    }

    /**
     * Playback must never start without focus. A transient loss pauses the reminder
     * without dismissing it; a permanent loss dismisses it like the stop action.
     */
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        handler.post {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> stopAlarmAndSelf()
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    try {
                        player?.pause()
                    } catch (_: RuntimeException) {
                    }
                    try {
                        vibrator?.cancel()
                    } catch (_: RuntimeException) {
                    }
                    vibrator = null
                }
                AudioManager.AUDIOFOCUS_GAIN -> if (activeKey != null) {
                    try {
                        player?.start()
                    } catch (_: RuntimeException) {
                    }
                }
            }
        }
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let { request ->
            try {
                audioManager?.abandonAudioFocusRequest(request)
            } catch (_: RuntimeException) {
            }
        }
        audioFocusRequest = null
        audioManager = null
    }

    private fun vibrate() {
        try {
            val service = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            if (service?.hasVibrator() == true) {
                vibrator = service
                service.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 700, 700), 0),
                )
            }
        } catch (_: RuntimeException) {
            vibrator = null
        }
    }

    private fun releasePlayer() {
        try {
            player?.stop()
        } catch (_: RuntimeException) {
        }
        try {
            player?.release()
        } catch (_: RuntimeException) {
        }
        player = null
    }

    private fun cleanupRinging() {
        handler.removeCallbacks(autoStop)
        try {
            vibrator?.cancel()
        } catch (_: RuntimeException) {
        }
        vibrator = null
        abandonAudioFocus()
        releasePlayer()
        val current = AlarmSession.active.value
        if (activeKey != null && current?.alarm?.key == activeKey) {
            AlarmSession.set(null)
        }
        activeKey = null
        pendingKey = null
    }

    private fun stopAlarmAndSelf() {
        cleanupRinging()
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java)?.cancel(AlarmNotifications.NOTIFICATION_ID)
        stopSelf()
    }

    override fun onDestroy() {
        cleanupRinging()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val AUTO_STOP_MILLIS = 10 * 60 * 1000L
    }
}
