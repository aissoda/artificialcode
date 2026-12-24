package com.waktu.app.alarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveReminder(
    val alarm: ScheduledAlarm,
    val mode: ReminderMode,
    val preview: Boolean = false,
)

/** The reminder currently ringing, shared by the foreground service and its screen. */
object AlarmSession {
    private val _active = MutableStateFlow<ActiveReminder?>(null)
    val active: StateFlow<ActiveReminder?> = _active.asStateFlow()

    fun set(reminder: ActiveReminder?) {
        _active.value = reminder
    }
}
