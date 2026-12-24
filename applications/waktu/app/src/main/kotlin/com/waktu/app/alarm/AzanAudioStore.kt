package com.waktu.app.alarm

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.CancellationException

enum class AzanAudioStatus {
    NONE,
    READY,
    MISSING,
    PERMISSION_REQUIRED,
    UNREADABLE,
}

data class AzanAudioSelection(
    val uri: String? = null,
    val displayName: String? = null,
)

data class AzanAudioState(
    val selection: AzanAudioSelection = AzanAudioSelection(),
    val status: AzanAudioStatus = AzanAudioStatus.NONE,
    val message: String? = null,
) {
    val hasPlayableAudio: Boolean get() = status == AzanAudioStatus.READY
}

/**
 * Raw persisted recordings. The legacy shared keys are the fallback for every prayer without
 * its own override, so an upgrade keeps the recording the user already selected.
 */
data class AzanAudioRecords(
    val shared: AzanAudioSelection = AzanAudioSelection(),
    val prayers: Map<Prayer, AzanAudioSelection> = emptyMap(),
) {
    fun selectionFor(prayer: Prayer): AzanAudioSelection =
        prayers[prayer]?.takeIf { !it.uri.isNullOrBlank() } ?: shared

    fun referencedUris(): Set<String> =
        (listOf(shared) + prayers.values)
            .mapNotNull { it.uri?.takeIf(String::isNotBlank) }
            .toSet()

    fun update(prayer: Prayer?, selection: AzanAudioSelection): AzanAudioRecords =
        if (prayer == null) copy(shared = selection)
        else copy(prayers = prayers + (prayer to selection))

    fun remove(prayer: Prayer?): AzanAudioRecords =
        if (prayer == null) copy(shared = AzanAudioSelection())
        else copy(prayers = prayers - prayer)
}

data class AzanAudioStates(
    val shared: AzanAudioState = AzanAudioState(),
    val prayers: Map<Prayer, AzanAudioState> = emptyMap(),
) {
    fun forPrayer(prayer: Prayer): AzanAudioState = prayers[prayer] ?: shared
}

interface AzanAudioSource {
    val state: Flow<AzanAudioState>
    val states: Flow<AzanAudioStates>

    suspend fun current(): AzanAudioState
    suspend fun currentFor(prayer: Prayer): AzanAudioState
}

interface AzanAudioStore : AzanAudioSource {
    suspend fun select(
        uri: Uri,
        displayName: String? = null,
        prayer: Prayer? = null,
    ): AzanAudioState

    /** Clears one prayer override, or the shared fallback when [prayer] is null. */
    suspend fun clear(prayer: Prayer? = null)
}

private val Context.azanAudioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "azan_audio",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DataStoreAzanAudioStore(
    private val context: Context,
) : AzanAudioStore {
    private val preferences: Flow<Preferences> = context.azanAudioDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    private val records: Flow<AzanAudioRecords> = preferences.map(::decode)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val states: Flow<AzanAudioStates> = records.mapLatest(::validateAll)

    override val state: Flow<AzanAudioState> = states.map { it.shared }

    override suspend fun current(): AzanAudioState = state.first()

    override suspend fun currentFor(prayer: Prayer): AzanAudioState = states.first().forPrayer(prayer)

    private fun decode(prefs: Preferences): AzanAudioRecords {
        val shared = AzanAudioSelection(
            uri = prefs[KEY_URI],
            displayName = prefs[KEY_NAME],
        )
        val prayers = Prayer.entries.mapNotNull { prayer ->
            val uri = prefs[uriKey(prayer)]?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            prayer to AzanAudioSelection(uri, prefs[nameKey(prayer)])
        }.toMap()
        return AzanAudioRecords(shared, prayers)
    }

    override suspend fun select(
        uri: Uri,
        displayName: String?,
        prayer: Prayer?,
    ): AzanAudioState {
        val permission = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                true
            } catch (_: SecurityException) {
                false
            } catch (_: RuntimeException) {
                false
            }
        }
        val candidate = AzanAudioSelection(uri.toString(), displayName)
        if (!permission) {
            return AzanAudioState(
                selection = candidate,
                status = AzanAudioStatus.PERMISSION_REQUIRED,
                message = "Akses kekal kepada fail audio tidak diberikan. Rakaman lama dikekalkan.",
            )
        }

        val previous = records.first()
        val previousSelection = if (prayer == null) previous.shared else previous.prayers[prayer]
        val candidateState = validate(candidate)
        if (!candidateState.hasPlayableAudio) {
            // Never replace a working recording with a broken one. Release only the new
            // grant when no stored selection still uses it.
            if (previousSelection?.uri != candidate.uri && uri.toString() !in previous.referencedUris()) {
                releasePersisted(uri)
            }
            return candidateState.copy(
                message = candidateState.message
                    ?: "Fail baharu tidak dapat dibaca. Rakaman lama dikekalkan.",
            )
        }

        val updated = previous.update(prayer, candidate)
        context.azanAudioDataStore.edit { prefs ->
            if (prayer == null) {
                prefs[KEY_URI] = uri.toString()
                if (displayName.isNullOrBlank()) prefs.remove(KEY_NAME) else prefs[KEY_NAME] = displayName
            } else {
                prefs[uriKey(prayer)] = uri.toString()
                if (displayName.isNullOrBlank()) prefs.remove(nameKey(prayer)) else prefs[nameKey(prayer)] = displayName
            }
        }
        val replaced = previousSelection?.uri?.takeIf { it.isNotBlank() && it != uri.toString() }
        if (replaced != null && replaced !in updated.referencedUris()) {
            runCatching { Uri.parse(replaced) }.getOrNull()?.let { releasePersisted(it) }
        }
        return if (prayer == null) current() else currentFor(prayer)
    }

    override suspend fun clear(prayer: Prayer?) {
        val previous = records.first()
        val removed = if (prayer == null) previous.shared.uri else previous.prayers[prayer]?.uri
        val updated = previous.remove(prayer)
        context.azanAudioDataStore.edit { prefs ->
            if (prayer == null) {
                prefs.remove(KEY_URI)
                prefs.remove(KEY_NAME)
            } else {
                prefs.remove(uriKey(prayer))
                prefs.remove(nameKey(prayer))
            }
        }
        if (!removed.isNullOrBlank() && removed !in updated.referencedUris()) {
            runCatching { Uri.parse(removed) }.getOrNull()?.let { releasePersisted(it) }
        }
    }

    private suspend fun validateAll(current: AzanAudioRecords): AzanAudioStates {
        val distinct = (listOf(current.shared) + Prayer.entries.map(current::selectionFor)).distinct()
        val validated = distinct.associateWith { validate(it) }
        return AzanAudioStates(
            shared = validated.getValue(current.shared),
            prayers = Prayer.entries.associateWith { validated.getValue(current.selectionFor(it)) },
        )
    }

    private suspend fun releasePersisted(uri: Uri) {
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // The grant was already lost or is not owned by this app.
            } catch (_: IllegalArgumentException) {
                // Not a persistable grant; nothing to release.
            }
        }
    }

    private suspend fun validate(selected: AzanAudioSelection): AzanAudioState {
        val raw = selected.uri ?: return AzanAudioState(
            selection = selected,
            status = AzanAudioStatus.NONE,
            message = "Tiada rakaman azan tempatan dipilih.",
        )
        return withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openAssetFileDescriptor(Uri.parse(raw), "r")?.use {
                    AzanAudioState(selection = selected, status = AzanAudioStatus.READY)
                } ?: AzanAudioState(
                    selection = selected,
                    status = AzanAudioStatus.MISSING,
                    message = "Fail audio tidak ditemui. Pilih semula rakaman azan.",
                )
            } catch (_: SecurityException) {
                AzanAudioState(
                    selection = selected,
                    status = AzanAudioStatus.PERMISSION_REQUIRED,
                    message = "Akses kepada fail audio telah hilang. Pilih semula fail.",
                )
            } catch (_: FileNotFoundException) {
                AzanAudioState(
                    selection = selected,
                    status = AzanAudioStatus.MISSING,
                    message = "Fail audio tidak ditemui. Pilih semula rakaman azan.",
                )
            } catch (_: IOException) {
                AzanAudioState(
                    selection = selected,
                    status = AzanAudioStatus.UNREADABLE,
                    message = "Fail audio tidak dapat dibaca. Pilih semula fail.",
                )
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                AzanAudioState(
                    selection = selected,
                    status = AzanAudioStatus.UNREADABLE,
                    message = "Fail audio tidak dapat dibaca. Pilih semula fail.",
                )
            }
        }
    }

    private companion object {
        val KEY_URI = stringPreferencesKey("azan_audio_uri")
        val KEY_NAME = stringPreferencesKey("azan_audio_name")
        fun uriKey(prayer: Prayer) = stringPreferencesKey("azan_audio_uri_${prayer.code}")
        fun nameKey(prayer: Prayer) = stringPreferencesKey("azan_audio_name_${prayer.code}")
    }
}
