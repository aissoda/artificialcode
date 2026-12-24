package com.waktu.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.waktu.app.WaktuApplication
import com.waktu.app.alarm.AlarmCoordinator
import com.waktu.app.alarm.AlarmIntents
import com.waktu.app.alarm.AlarmSettings
import com.waktu.app.alarm.AlarmSettingsStore
import com.waktu.app.alarm.AlarmState
import com.waktu.app.alarm.AzanAudioState
import com.waktu.app.alarm.AzanAudioStore
import com.waktu.app.alarm.Prayer
import com.waktu.app.alarm.PrayerAlarmService
import com.waktu.app.alarm.ReminderMode
import com.waktu.app.alarm.ReminderOptions
import com.waktu.app.alarm.ScheduledAlarm
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.preferences.AppLanguage
import com.waktu.app.data.preferences.AppTheme
import com.waktu.app.data.preferences.DisplayMode
import com.waktu.app.data.preferences.AppearanceStore
import com.waktu.app.data.preferences.ZoneSelectionStore
import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.PrayerDay
import com.waktu.app.data.timetable.TimetableRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalTime

data class AlarmSettingsUiState(
    val settings: AlarmSettings = AlarmSettings(),
    val zone: PrayerZone = PrayerZones.default,
    val explicitZone: Boolean = false,
    val alarm: AlarmState = AlarmState(),
    val theme: AppTheme = AppTheme.default,
    val mode: DisplayMode = DisplayMode.SYSTEM,
    val expanded: Boolean = false,
    val language: AppLanguage = AppLanguage.current(),
    val audio: AzanAudioState = AzanAudioState(),
    val prayerAudio: Map<Prayer, AzanAudioState> = emptyMap(),
    val previewError: String? = null,
    val sourceDay: PrayerDay? = null,
    val isLoading: Boolean = true,
)

class AlarmSettingsViewModel(
    private val application: Application,
    private val settingsStore: AlarmSettingsStore,
    zoneStore: ZoneSelectionStore,
    private val coordinator: AlarmCoordinator,
    private val appearanceStore: AppearanceStore,
    private val audioStore: AzanAudioStore,
    private val timetableRepository: TimetableRepository,
    private val clock: Clock = MalaysiaTime.clock(),
) : ViewModel() {
    private val _state = MutableStateFlow(AlarmSettingsUiState())
    val state: StateFlow<AlarmSettingsUiState> = _state.asStateFlow()
    private val alarmMutations = Mutex()

    init {
        viewModelScope.launch {
            combine(
                settingsStore.settings,
                zoneStore.selectedZone,
                zoneStore.hasExplicitSelection,
                coordinator.state,
                audioStore.states,
            ) { settings, zone, explicit, alarm, audio ->
                AlarmSettingsUiState(
                    settings = settings,
                    zone = zone,
                    explicitZone = explicit,
                    alarm = alarm,
                    audio = audio.shared,
                    prayerAudio = audio.prayers,
                    isLoading = false,
                )
            }.combine(appearanceStore.theme) { state, theme -> state.copy(theme = theme) }
                .combine(appearanceStore.mode) { state, mode -> state.copy(mode = mode) }
                .combine(appearanceStore.expanded) { state, expanded -> state.copy(expanded = expanded) }
                .collect { next -> _state.update { next.copy(sourceDay = it.sourceDay) } }
        }
        viewModelScope.launch {
            zoneStore.selectedZone.collectLatest { zone ->
                timetableRepository
                    .observeDay(zone.code, MalaysiaTime.today(clock))
                    .collect { day -> _state.update { it.copy(sourceDay = day) } }
            }
        }
    }

    private fun mutateAlarm(change: suspend () -> Unit) {
        viewModelScope.launch {
            alarmMutations.withLock { change() }
            coordinator.requestSync()
        }
    }

    fun setEnabled(enabled: Boolean) = mutateAlarm {
        settingsStore.setEnabled(enabled)
    }

    fun setPrayer(prayer: Prayer, enabled: Boolean) = mutateAlarm {
        settingsStore.setPrayer(prayer, enabled)
    }

    fun toggleSound(prayer: Prayer) = mutateAlarm {
        settingsStore.toggleSound(prayer)
    }

    fun toggleVibrate(prayer: Prayer) = mutateAlarm {
        settingsStore.toggleVibrate(prayer)
    }

    fun setAlertEnabled(prayer: Prayer, enabled: Boolean, minutes: Int? = null) = mutateAlarm {
        settingsStore.setAlertEnabled(prayer, enabled, minutes)
    }

    fun setLead(prayer: Prayer, minutes: Int) = mutateAlarm {
        settingsStore.setLead(prayer, minutes)
    }

    fun setExpanded(expanded: Boolean) {
        viewModelScope.launch { appearanceStore.setExpanded(expanded) }
    }

    fun setReminder(prayer: Prayer, options: ReminderOptions) = mutateAlarm {
        settingsStore.setReminder(prayer, options)
    }

    fun selectAzanAudio(uri: Uri, prayer: Prayer? = null) {
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) {
                runCatching {
                    application.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull()
            }
            val result = runCatching { audioStore.select(uri, name, prayer) }.getOrElse { error ->
                AzanAudioState(
                    status = com.waktu.app.alarm.AzanAudioStatus.UNREADABLE,
                    message = "Rakaman tidak dapat disimpan: ${error.message ?: "ralat"}",
                )
            }
            if (result.hasPlayableAudio) {
                alarmMutations.withLock { settingsStore.useAzanRecording(prayer) }
                coordinator.requestSync()
            } else {
                _state.update { it.copy(previewError = result.message) }
            }
        }
    }

    fun clearAzanAudio(prayer: Prayer? = null) {
        viewModelScope.launch { audioStore.clear(prayer) }
    }

    fun preview(prayer: Prayer, options: ReminderOptions) {
        val mode = options.mode
        if (mode == ReminderMode.OFF) return
        viewModelScope.launch {
            try {
                val clock = MalaysiaTime.clock()
                val zone = state.value.zone
                val alarm = ScheduledAlarm(
                    zoneCode = zone.code,
                    date = MalaysiaTime.today(clock),
                    prayer = prayer,
                    time = LocalTime.now(clock.withZone(MalaysiaTime.zone)),
                    triggerAtMillis = clock.millis(),
                )
                val intent = Intent(application, PrayerAlarmService::class.java).apply {
                    action = AlarmIntents.ACTION_PREVIEW
                }
                AlarmIntents.putAlarm(intent, alarm)
                intent.putExtra(AlarmIntents.EXTRA_MODE, mode.storageKey)
                intent.putExtra(AlarmIntents.EXTRA_VOLUME, options.volume)
                intent.putExtra(AlarmIntents.EXTRA_SHORT_VIBRATION, options.shortVibration)
                intent.putExtra(AlarmIntents.EXTRA_PREVIEW, true)
                ContextCompat.startForegroundService(application, intent)
            } catch (error: Exception) {
                _state.update {
                    it.copy(previewError = "Pratonton tidak dapat dimulakan: ${error.message ?: "ralat"}")
                }
            }
        }
    }

    fun refreshCapabilities() {
        coordinator.requestSync()
    }

    fun setTheme(theme: AppTheme) {
        viewModelScope.launch { appearanceStore.set(theme) }
    }

    fun setMode(mode: DisplayMode) {
        viewModelScope.launch { appearanceStore.setMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        if (language != state.value.language) AppLanguage.apply(language)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as WaktuApplication
                val container = application.container
                AlarmSettingsViewModel(
                    application = application,
                    settingsStore = container.alarmSettingsStore,
                    zoneStore = container.selectedZoneStore,
                    coordinator = container.alarmCoordinator,
                    appearanceStore = container.appearanceStore,
                    audioStore = container.azanAudioStore,
                    timetableRepository = container.timetableRepository,
                )
            }
        }
    }
}
