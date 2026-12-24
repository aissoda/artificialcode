package com.waktu.app.alarm

import android.content.Context

/** Remembers exactly which alarms this process scheduled so stale ones can be cancelled. */
interface AlarmLedger {
    fun read(): Set<String>

    fun write(keys: Set<String>)
}

class SharedPreferencesAlarmLedger(context: Context) : AlarmLedger {
    private val preferences = context.applicationContext
        .getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override fun read(): Set<String> =
        preferences.getStringSet(KEY_KEYS, emptySet()).orEmpty().toSet()

    override fun write(keys: Set<String>) {
        preferences.edit().putStringSet(KEY_KEYS, keys.toSet()).apply()
    }

    private companion object {
        const val FILE_NAME = "alarm_ledger"
        const val KEY_KEYS = "scheduled_alarm_keys"
    }
}
