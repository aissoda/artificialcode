package com.waktu.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

private val Context.plannerDataStore by preferencesDataStore(name = "planner")

@Serializable
data class AgendaItem(val id: String, val title: String, val time: String?)

/** Gregorian dates are stable across zone changes and timetable refreshes. */
class PlannerStore(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.plannerDataStore)

    private fun key(date: LocalDate) = stringPreferencesKey(date.toString())

    private fun Preferences.entries(date: LocalDate): List<AgendaItem> =
        this[key(date)]?.let { Json.decodeFromString<List<AgendaItem>>(it) }.orEmpty()

    fun agenda(date: LocalDate) = store.data.map { prefs ->
        prefs.entries(date).sortedWith(compareBy({ it.time }, { it.title }))
    }

    fun allEntries() = store.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            val date = runCatching { LocalDate.parse(key.name) }.getOrNull() ?: return@mapNotNull null
            val json = value as? String ?: return@mapNotNull null
            date to (runCatching { Json.decodeFromString<List<AgendaItem>>(json) }.getOrDefault(emptyList()))
        }.flatMap { (date, entries) -> entries.map { date to it } }
    }

    suspend fun save(date: LocalDate, id: String?, title: String, time: LocalTime?) {
        require(title.isNotBlank())
        store.edit { prefs ->
            val entries = prefs.entries(date)
            require(id == null || entries.any { it.id == id })
            val item = AgendaItem(id ?: UUID.randomUUID().toString(), title.trim(), time?.toString())
            prefs[key(date)] = Json.encodeToString(entries.filterNot { it.id == id } + item)
        }
    }

    suspend fun delete(date: LocalDate, id: String) {
        store.edit { prefs ->
            val remaining = prefs.entries(date).filterNot { it.id == id }
            if (remaining.isEmpty()) prefs.remove(key(date))
            else prefs[key(date)] = Json.encodeToString(remaining)
        }
    }
}
