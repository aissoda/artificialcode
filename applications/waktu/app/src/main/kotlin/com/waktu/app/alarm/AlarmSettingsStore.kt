package com.waktu.app.alarm

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

data class ReminderOptions(
    val mode: ReminderMode,
    val lead: Int = 0,
    val volume: Int = 100,
    val shortVibration: Boolean = true,
) {
    init {
        require(AlarmSettings.isValidLead(lead))
        require(volume in 0..100)
    }

    val vibrate get() = when (mode) {
        ReminderMode.SHORT -> shortVibration
        ReminderMode.FULL, ReminderMode.VIBRATE -> true
        else -> false
    }
    val hasAudio get() = mode == ReminderMode.SHORT || mode == ReminderMode.FULL || mode == ReminderMode.AZAN
    val playsSound get() = hasAudio && volume > 0

    // SHORT is the only legacy sound without separate vibrating and non-vibrating modes.
    fun withVibration(on: Boolean) = when (mode) {
        ReminderMode.OFF -> this
        ReminderMode.SHORT -> copy(shortVibration = on)
        ReminderMode.FULL, ReminderMode.AZAN -> copy(mode = if (on) ReminderMode.FULL else ReminderMode.AZAN)
        ReminderMode.SILENT, ReminderMode.VIBRATE -> copy(mode = if (on) ReminderMode.VIBRATE else ReminderMode.SILENT)
    }
}

data class AlarmSettings(
    val enabled: Boolean = false,
    val modes: Map<Prayer, ReminderMode> = defaults(),
    val preReminderMinutes: Map<Prayer, Int> = emptyMap(),
    /** Last positive advance-alert minutes, kept while the alert toggle is off. */
    val lastPreReminderMinutes: Map<Prayer, Int> = emptyMap(),
    /** Last deliberate non-OFF mode, so switching a prayer off does not forget its choice. */
    val lastModes: Map<Prayer, ReminderMode> = emptyMap(),
    val volumes: Map<Prayer, Int> = emptyMap(),
    val shortVibrations: Map<Prayer, Boolean> = emptyMap(),
    /** Sound choice kept while sound is off, muted, or at zero volume. */
    val soundKinds: Map<Prayer, SoundKind> = emptyMap(),
) {
    fun options(prayer: Prayer) = ReminderOptions(
        modeOf(prayer), leadOf(prayer), volumes[prayer] ?: 100, shortVibrations[prayer] ?: true,
    )

    /** Active reminder kinds. Pre-reminders are separate alarms with the same prayer key. */
    val prayers: Set<Prayer>
        get() = modes.filterValues { it != ReminderMode.OFF }.keys

    fun modeOf(prayer: Prayer): ReminderMode = modes[prayer] ?: ReminderMode.OFF

    fun leadOf(prayer: Prayer): Int = preReminderMinutes[prayer] ?: 0

    fun lastLeadOf(prayer: Prayer): Int? =
        lastPreReminderMinutes[prayer]?.takeIf { it in 1..MAX_LEAD_MINUTES }

    fun lastModeOf(prayer: Prayer): ReminderMode =
        lastModes[prayer]?.takeIf { it != ReminderMode.OFF }
            ?: modeOf(prayer).takeIf { it != ReminderMode.OFF }
            ?: if (prayer.isObligatory) ReminderMode.FULL else ReminderMode.AZAN

    fun soundKindOf(prayer: Prayer): SoundKind {
        soundKinds[prayer]?.let { return it }
        return when (modeOf(prayer)) {
            ReminderMode.SHORT -> SoundKind.CHIME
            ReminderMode.FULL, ReminderMode.AZAN -> SoundKind.AZAN
            else -> when (lastModes[prayer]) {
                ReminderMode.SHORT -> SoundKind.CHIME
                ReminderMode.FULL, ReminderMode.AZAN -> SoundKind.AZAN
                else -> SoundKind.AZAN
            }
        }
    }

    /** Compatibility constructor used by older tests and callers. */
    constructor(enabled: Boolean, prayers: Set<Prayer>) : this(
        enabled = enabled,
        modes = Prayer.entries.associateWith {
            if (it in prayers) ReminderMode.FULL else ReminderMode.OFF
        },
    )

    companion object {
        const val MAX_LEAD_MINUTES = 30
        val PRE_REMINDER_OPTIONS: List<Int> = (0..MAX_LEAD_MINUTES).toList()

        fun isValidLead(minutes: Int): Boolean = minutes in 0..MAX_LEAD_MINUTES

        fun encodePreReminders(minutes: Map<Prayer, Int>): Set<String> =
            minutes.map { (prayer, value) -> "${prayer.code}:$value" }.toSet()

        fun defaults(): Map<Prayer, ReminderMode> = Prayer.entries.associateWith {
            if (it.isObligatory) ReminderMode.FULL else ReminderMode.OFF
        }

        /**
         * Upgrade-safe decoding. A stored mode set is authoritative; without it the legacy
         * enabled_prayers set (or master-only WKT-7 install) maps to SHORT/OFF so existing
         * users keep an audible local chime without needing a recording they never chose.
         * A true fresh install has no stored master switch and gets the FULL defaults.
         */
        fun fromStored(
            enabled: Boolean?,
            storedPrayers: Set<String>?,
            storedModes: Set<String>? = null,
            storedPreReminders: Set<String>? = null,
            storedLastModes: Set<String>? = null,
            storedLastPreReminders: Set<String>? = null,
            storedSoundKinds: Set<String>? = null,
        ): AlarmSettings {
            val modes = when {
                storedModes != null -> {
                    val parsed = storedModes.mapNotNull { entry ->
                        val parts = entry.split(':')
                        if (parts.size != 2) return@mapNotNull null
                        val prayer = Prayer.byCode(parts[0]) ?: return@mapNotNull null
                        prayer to ReminderMode.fromStored(parts[1])
                    }.toMap()
                    Prayer.entries.associateWith { parsed[it] ?: ReminderMode.OFF }
                }

                storedPrayers != null -> Prayer.entries.associateWith { prayer ->
                    if (prayer.code in storedPrayers || prayer.name in storedPrayers) {
                        ReminderMode.SHORT
                    } else {
                        ReminderMode.OFF
                    }
                }

                // WKT-7 could persist only the master switch. Keep those users audible with
                // the short local tone instead of silently upgrading them to FULL azan,
                // which would require a recording they never selected.
                enabled != null -> Prayer.entries.associateWith { prayer ->
                    if (prayer.isObligatory) ReminderMode.SHORT else ReminderMode.OFF
                }

                else -> defaults()
            }

            val preReminders = storedPreReminders.orEmpty().mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size != 2) return@mapNotNull null
                val prayer = Prayer.byCode(parts[0]) ?: return@mapNotNull null
                val minutes = parts[1].toIntOrNull() ?: return@mapNotNull null
                if (!isValidLead(minutes)) return@mapNotNull null
                prayer to minutes
            }.toMap()

            val lastModes = storedLastModes.orEmpty().mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size != 2) return@mapNotNull null
                val prayer = Prayer.byCode(parts[0]) ?: return@mapNotNull null
                val mode = ReminderMode.fromStored(parts[1])
                if (mode == ReminderMode.OFF) return@mapNotNull null
                prayer to mode
            }.toMap()

            val lastPreReminders = storedLastPreReminders.orEmpty().mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size != 2) return@mapNotNull null
                val prayer = Prayer.byCode(parts[0]) ?: return@mapNotNull null
                val minutes = parts[1].toIntOrNull() ?: return@mapNotNull null
                if (minutes !in 1..MAX_LEAD_MINUTES) return@mapNotNull null
                prayer to minutes
            }.toMap()

            val soundKinds = storedSoundKinds.orEmpty().mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size != 2) return@mapNotNull null
                val prayer = Prayer.byCode(parts[0]) ?: return@mapNotNull null
                val kind = SoundKind.fromStored(parts[1]) ?: return@mapNotNull null
                prayer to kind
            }.toMap()

            return AlarmSettings(
                enabled = enabled == true,
                modes = modes,
                preReminderMinutes = preReminders,
                lastPreReminderMinutes = lastPreReminders,
                lastModes = lastModes,
                soundKinds = soundKinds,
            )
        }
    }
}

interface AlarmSettingsSource {
    val settings: Flow<AlarmSettings>

    suspend fun current(): AlarmSettings
}

interface AlarmSettingsStore : AlarmSettingsSource {
    suspend fun setEnabled(enabled: Boolean)

    suspend fun setReminder(prayer: Prayer, options: ReminderOptions)
    suspend fun setPrayer(prayer: Prayer, enabled: Boolean)

    /** Toggles only the audio component, preserving chosen sound, vibration, volume and lead. */
    suspend fun toggleSound(prayer: Prayer)

    /** Toggles only the vibration component, preserving audio, volume and lead. */
    suspend fun toggleVibrate(prayer: Prayer)

    /**
     * Marks the selected recording as the sound choice. Converts a legacy chime for [prayer]
     * (or every prayer when null) into azan without changing whether sound is currently off.
     */
    suspend fun useAzanRecording(prayer: Prayer? = null)

    /**
     * Enables or disables the advance alert notification only. Returns false when enabling
     * was requested without a supplied or remembered positive lead or while the row is off.
     */
    suspend fun setAlertEnabled(prayer: Prayer, enabled: Boolean, minutes: Int? = null): Boolean

    /** Changes the advance alert minutes (0 turns it off while remembering the last positive value). */
    suspend fun setLead(prayer: Prayer, minutes: Int)
}

private val Context.alarmDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "alarm_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DataStoreAlarmSettingsStore(
    private val store: DataStore<Preferences>,
) : AlarmSettingsStore {
    constructor(context: Context) : this(context.alarmDataStore)

    private val preferences: Flow<Preferences> = store.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    override val settings: Flow<AlarmSettings> = preferences.map(::decode)

    private fun decode(prefs: Preferences) =
        AlarmSettings.fromStored(
            enabled = prefs[KEY_ENABLED],
            storedPrayers = prefs[KEY_PRAYERS],
            storedModes = prefs[KEY_MODES],
            storedPreReminders = prefs[KEY_PRE_REMINDERS],
            storedLastModes = prefs[KEY_LAST_MODES],
            storedLastPreReminders = prefs[KEY_LAST_LEADS],
            storedSoundKinds = prefs[KEY_SOUND_KINDS],
        ).copy(
            volumes = Prayer.entries.associateWith { (prefs[volumeKey(it)] ?: 100).coerceIn(0, 100) },
            shortVibrations = Prayer.entries.associateWith { prefs[shortVibrationKey(it)] ?: true },
        )

    override suspend fun current(): AlarmSettings = settings.first()

    override suspend fun setEnabled(enabled: Boolean) {
        store.edit { prefs ->
            // Freeze the existing selection before changing the master switch, including
            // explicitly empty selections and master-only settings from older installs.
            if (prefs[KEY_MODES] == null) {
                val modes = AlarmSettings.fromStored(prefs[KEY_ENABLED], prefs[KEY_PRAYERS]).modes
                prefs[KEY_MODES] = modes.map { (kind, value) ->
                    "${kind.code}:${value.storageKey}"
                }.toSet()
                prefs[KEY_PRAYERS] = modes.filterValues { it != ReminderMode.OFF }
                    .keys.map { it.code }.toSet()
            }
            prefs[KEY_ENABLED] = enabled
        }
    }

    override suspend fun setPrayer(prayer: Prayer, enabled: Boolean) = update(prayer) { current ->
        current.options(prayer).copy(mode = if (enabled) current.lastModeOf(prayer) else ReminderMode.OFF)
    }

    override suspend fun setReminder(prayer: Prayer, options: ReminderOptions) = update(prayer) { options }

    override suspend fun toggleSound(prayer: Prayer) = update(prayer) { current ->
        val options = current.options(prayer)
        when {
            options.mode == ReminderMode.OFF -> options
            options.playsSound -> {
                val mode = if (options.vibrate) ReminderMode.VIBRATE else ReminderMode.SILENT
                options.copy(mode = mode)
            }
            else -> {
                val mode = when (current.soundKindOf(prayer)) {
                    SoundKind.CHIME -> ReminderMode.SHORT
                    SoundKind.AZAN -> if (options.vibrate) ReminderMode.FULL else ReminderMode.AZAN
                }
                options.copy(
                    mode = mode,
                    volume = if (options.volume == 0) 100 else options.volume,
                    shortVibration = if (mode == ReminderMode.SHORT) {
                        options.vibrate
                    } else {
                        options.shortVibration
                    },
                )
            }
        }
    }

    override suspend fun toggleVibrate(prayer: Prayer) = update(prayer) { current ->
        val options = current.options(prayer)
        if (options.mode == ReminderMode.OFF) options else options.withVibration(!options.vibrate)
    }

    override suspend fun useAzanRecording(prayer: Prayer?) {
        store.edit { prefs ->
            val targets = prayer?.let { listOf(it) } ?: Prayer.entries
            for (target in targets) {
                val current = decode(prefs)
                val options = current.options(target)
                val mode = if (options.mode == ReminderMode.SHORT) {
                    if (options.vibrate) ReminderMode.FULL else ReminderMode.AZAN
                } else {
                    options.mode
                }
                val last = current.lastModes.toMutableMap()
                if (last[target] == ReminderMode.SHORT) {
                    last[target] = if (options.shortVibration) ReminderMode.FULL else ReminderMode.AZAN
                }
                val updated = current.copy(
                    soundKinds = current.soundKinds + (target to SoundKind.AZAN),
                    lastModes = last,
                )
                writeOptions(prefs, updated, target, options.copy(mode = mode))
            }
        }
    }

    override suspend fun setAlertEnabled(prayer: Prayer, enabled: Boolean, minutes: Int?): Boolean {
        var applied = false
        store.edit { prefs ->
            val current = decode(prefs)
            val options = current.options(prayer)
            if (enabled) {
                if (options.mode == ReminderMode.OFF) return@edit
                val chosen = minutes?.takeIf { it in 1..AlarmSettings.MAX_LEAD_MINUTES }
                    ?: current.lastLeadOf(prayer)
                    ?: return@edit
                writeOptions(prefs, current, prayer, options.copy(lead = chosen))
            } else {
                writeOptions(prefs, current, prayer, options.copy(lead = 0))
            }
            applied = true
        }
        return applied
    }

    override suspend fun setLead(prayer: Prayer, minutes: Int) {
        require(AlarmSettings.isValidLead(minutes))
        update(prayer) { current -> current.options(prayer).copy(lead = minutes) }
    }

    private suspend fun update(prayer: Prayer, change: (AlarmSettings) -> ReminderOptions) {
        store.edit { prefs ->
            val current = decode(prefs)
            writeOptions(prefs, current, prayer, change(current))
        }
    }

    private fun writeOptions(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        current: AlarmSettings,
        prayer: Prayer,
        options: ReminderOptions,
    ) {
        val mode = options.mode
        val modes = current.modes.toMutableMap()
        modes[prayer] = mode
        prefs[KEY_MODES] = modes.map { (kind, value) -> "${kind.code}:${value.storageKey}" }.toSet()
        // Keep the legacy key coherent for an older installed version.
        prefs[KEY_PRAYERS] = modes.filterValues { it != ReminderMode.OFF }.keys.map { it.code }.toSet()
        val soundKind = when (mode) {
            ReminderMode.SHORT -> SoundKind.CHIME
            ReminderMode.FULL, ReminderMode.AZAN -> SoundKind.AZAN
            else -> current.soundKindOf(prayer)
        }
        val soundKinds = current.soundKinds.toMutableMap()
        soundKinds[prayer] = soundKind
        prefs[KEY_SOUND_KINDS] = soundKinds.map { (kind, value) ->
            "${kind.code}:${value.storageKey}"
        }.toSet()
        val remembered = if (mode == ReminderMode.OFF) current.modeOf(prayer) else mode
        val last = current.lastModes.toMutableMap()
        if (remembered != ReminderMode.OFF) {
            last[prayer] = remembered
        }
        if (last.isNotEmpty()) {
            prefs[KEY_LAST_MODES] = last.map { (kind, value) ->
                "${kind.code}:${value.storageKey}"
            }.toSet()
        }
        prefs[volumeKey(prayer)] = options.volume
        prefs[shortVibrationKey(prayer)] = options.shortVibration
        val updated = current.preReminderMinutes.toMutableMap()
        if (options.lead == 0) updated.remove(prayer) else updated[prayer] = options.lead
        prefs[KEY_PRE_REMINDERS] = AlarmSettings.encodePreReminders(updated)
        if (options.lead > 0) {
            val lastLeads = current.lastPreReminderMinutes.toMutableMap()
            lastLeads[prayer] = options.lead
            prefs[KEY_LAST_LEADS] = lastLeads.map { (kind, value) -> "${kind.code}:$value" }.toSet()
        }
    }

    private companion object {
        fun volumeKey(prayer: Prayer) = intPreferencesKey("volume_${prayer.code}")
        fun shortVibrationKey(prayer: Prayer) = booleanPreferencesKey("short_vibrate_${prayer.code}")
        val KEY_ENABLED = booleanPreferencesKey("alarm_enabled")
        val KEY_PRAYERS = stringSetPreferencesKey("enabled_prayers")
        val KEY_MODES = stringSetPreferencesKey("reminder_modes")
        val KEY_PRE_REMINDERS = stringSetPreferencesKey("pre_reminder_minutes")
        val KEY_LAST_MODES = stringSetPreferencesKey("last_reminder_modes")
        val KEY_LAST_LEADS = stringSetPreferencesKey("last_pre_reminder_minutes")
        val KEY_SOUND_KINDS = stringSetPreferencesKey("sound_kinds")
    }
}
