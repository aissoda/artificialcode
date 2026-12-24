package com.waktu.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Reconciles a stored landing order with the panes this build supports. Unknown, duplicated and
 * stale entries are dropped; panes added in a later build are appended in their canonical order.
 */
object KnowledgePaneOrder {
    fun normalize(raw: String?, known: List<String>): List<String> {
        if (known.isEmpty()) return emptyList()
        val parsed = raw
            .orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it in known }
            .distinct()
        return parsed + known.filterNot { it in parsed }
    }

    fun serialize(order: List<String>): String = order.joinToString(",")
}

interface KnowledgeOrderStore {
    val order: Flow<List<String>>

    suspend fun save(order: List<String>)
}

private val Context.knowledgeOrderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "knowledge_order",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DataStoreKnowledgeOrderStore(
    private val context: Context,
) : KnowledgeOrderStore {
    override val order: Flow<List<String>> = context.knowledgeOrderDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs[KEY_ORDER].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() } }

    override suspend fun save(order: List<String>) {
        context.knowledgeOrderDataStore.edit { prefs ->
            prefs[KEY_ORDER] = KnowledgePaneOrder.serialize(order)
        }
    }

    private companion object {
        val KEY_ORDER = stringPreferencesKey("pane_order")
    }
}
