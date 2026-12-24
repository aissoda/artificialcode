package com.waktu.app.data.knowledge

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Raised when the on-disk store cannot be read or replaced. Nothing is published on failure. */
class KnowledgeStorageException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Narrow file seam so failure handling can be exercised on the JVM. */
internal interface KnowledgeFileOps {
    fun read(file: File): String

    fun write(file: File, text: String)

    /** Replace [target] with [source] so a failure leaves the previous target readable. */
    fun replace(source: File, target: File)

    fun delete(file: File)

    fun list(dir: File): List<File>
}

internal class KnowledgeStoreReplacer(
    private val atomicMove: (File, File) -> Unit = { source, target ->
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    },
    private val rename: (File, File) -> Boolean = { source, target -> source.renameTo(target) },
) {
    fun replace(source: File, target: File) {
        try {
            atomicMove(source, target)
        } catch (_: AtomicMoveNotSupportedException) {
            replaceWithBackup(source, target)
        }
    }

    private fun replaceWithBackup(source: File, target: File) {
        val backup = File(target.parentFile, target.name + ".bak")
        val hadTarget = target.exists()
        if (hadTarget) {
            // The primary is authoritative; any older backup is stale.
            if (backup.exists() && !backup.delete()) throw IOException("Cannot clear ${backup.name}")
            if (!rename(target, backup)) throw IOException("Cannot stage ${target.name}")
        }
        // With no primary, an existing backup is the only copy: leave it in place until the new
        // primary is installed. Deleting it first is what loses all metadata when this fails.
        if (!rename(source, target)) {
            if (hadTarget && backup.exists()) rename(backup, target)
            throw IOException("Cannot publish ${target.name}")
        }
        if (backup.exists()) backup.delete()
    }
}

internal object DefaultKnowledgeFileOps : KnowledgeFileOps {
    private val replacer = KnowledgeStoreReplacer()

    override fun read(file: File): String = file.readText()

    override fun write(file: File, text: String) {
        FileOutputStream(file).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
    }

    override fun replace(source: File, target: File) = replacer.replace(source, target)

    override fun delete(file: File) {
        if (file.exists() && !file.delete()) throw IOException("Cannot delete ${file.name}")
    }

    override fun list(dir: File): List<File> = dir.listFiles()?.toList().orEmpty()
}

/**
 * Local-only store for the Knowledge tab. Metadata lives in one JSON file; imported plain text
 * lives in app-private files. No network, no derived index and no generated content in this
 * release scope.
 *
 * Reads fail closed: a corrupt or unreadable store is reported instead of being treated as empty,
 * so a later edit cannot silently drop existing notes. Writes replace the store atomically and
 * only publish new state after the file is safely in place. A process-wide lock per directory plus
 * a fresh disk read before each mutation keeps separate instances from overwriting each other.
 */
class KnowledgeRepository internal constructor(
    private val root: File,
    private val clock: Clock,
    private val files: KnowledgeFileOps,
) {
    constructor(context: Context, clock: Clock = Clock.systemUTC()) : this(
        File(context.filesDir, "knowledge"),
        clock,
        DefaultKnowledgeFileOps,
    )

    private val textDir = File(root, "text")
    private val storeFile = File(root, "store.json")
    private val storeBackup = File(root, "store.json.bak")
    private val storeTemp = File(root, "store.json.tmp")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = locks.getOrPut(root.absoluteFile.normalize().path) { Mutex() }
    private val _store = MutableStateFlow(KnowledgeStore())
    val store: StateFlow<KnowledgeStore> = _store.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            reloadLocked()
            collectOrphansLocked()
        }
    }

    /**
     * Reads the current file, falling back to the previous copy if an interrupted replace left
     * the primary name absent. Throws [KnowledgeStorageException] when the bytes exist but cannot
     * be decoded; callers must not write until the operator resolves it.
     */
    private fun reloadLocked(): KnowledgeStore {
        textDir.mkdirs()
        runCatching { files.delete(storeTemp) }
        val source = when {
            storeFile.isFile -> storeFile
            storeBackup.isFile -> storeBackup
            else -> null
        }
        val store = if (source == null) {
            KnowledgeStore()
        } else {
            try {
                json.decodeFromString(KnowledgeStore.serializer(), files.read(source))
            } catch (e: KnowledgeStorageException) {
                throw e
            } catch (e: Exception) {
                throw KnowledgeStorageException("Knowledge store is unreadable", e)
            }
        }
        _store.value = store
        return store
    }

    private fun persistLocked(store: KnowledgeStore) {
        root.mkdirs()
        try {
            files.write(storeTemp, json.encodeToString(KnowledgeStore.serializer(), store))
            files.replace(storeTemp, storeFile)
        } catch (e: Exception) {
            runCatching { files.delete(storeTemp) }
            throw if (e is KnowledgeStorageException) e else {
                KnowledgeStorageException("Knowledge store could not be saved", e)
            }
        }
        _store.value = store
    }

    private fun collectOrphansLocked() {
        val referenced = _store.value.documents.map { it.fileName }.toSet()
        files.list(textDir).forEach { file ->
            if (file.isFile && file.name !in referenced) {
                runCatching { files.delete(file) }
            }
        }
    }

    suspend fun import(
        fileName: String?,
        mimeType: String?,
        collectionId: String?,
        shelfName: String? = null,
        opener: () -> InputStream?,
    ): KnowledgeImportResult = withContext(Dispatchers.IO) {
        if (!KnowledgeText.isSupported(mimeType, fileName)) {
            return@withContext KnowledgeImportResult.Failure(KnowledgeImportFailure.UNSUPPORTED)
        }
        val read = try {
            opener()?.use { stream -> readLimited(stream) }
        } catch (_: Exception) {
            ReadOutcome.Unreadable
        }
        val text = when (read) {
            is ReadOutcome.Text -> KnowledgeText.normalize(read.value)
            ReadOutcome.TooLarge ->
                return@withContext KnowledgeImportResult.Failure(KnowledgeImportFailure.TOO_LARGE)
            ReadOutcome.Unreadable, null ->
                return@withContext KnowledgeImportResult.Failure(KnowledgeImportFailure.UNREADABLE)
        }
        if (text.isEmpty()) {
            return@withContext KnowledgeImportResult.Failure(KnowledgeImportFailure.EMPTY)
        }
        mutex.withLock {
            var store = try {
                reloadLocked()
            } catch (_: KnowledgeStorageException) {
                return@withLock KnowledgeImportResult.Failure(KnowledgeImportFailure.STORAGE)
            }
            val targetCollection = when {
                shelfName != null -> {
                    val (id, updated) = findOrCreateCollectionLocked(store, shelfName)
                    store = updated
                    id
                }
                else -> collectionId?.takeIf { id -> store.collections.any { it.id == id } }
            }
            val id = UUID.randomUUID().toString()
            val textFile = File(textDir, "$id.txt")
            try {
                textDir.mkdirs()
                files.write(textFile, text)
            } catch (_: Exception) {
                runCatching { files.delete(textFile) }
                return@withLock KnowledgeImportResult.Failure(KnowledgeImportFailure.STORAGE)
            }
            val document = KnowledgeDocument(
                id = id,
                title = KnowledgeText.titleFrom(fileName),
                collectionId = targetCollection,
                fileName = "$id.txt",
                importedAt = clock.millis(),
                charCount = text.length,
            )
            try {
                persistLocked(store.copy(documents = store.documents + document))
            } catch (_: KnowledgeStorageException) {
                // The metadata never named this file, so remove it rather than leave a leak.
                runCatching { files.delete(textFile) }
                return@withLock KnowledgeImportResult.Failure(KnowledgeImportFailure.STORAGE)
            }
            KnowledgeImportResult.Success(document)
        }
    }

    suspend fun openDocument(id: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val store = reloadLocked()
            val document = store.documents.firstOrNull { it.id == id } ?: return@withLock null
            val file = File(textDir, document.fileName)
            if (!file.isFile) return@withLock null
            val text = try {
                files.read(file)
            } catch (e: Exception) {
                throw KnowledgeStorageException("Stored text is unreadable", e)
            }
            if (text.isEmpty()) return@withLock null
            persistLocked(
                store.copy(
                    documents = store.documents.map {
                        if (it.id == id) it.copy(lastOpenedAt = clock.millis()) else it
                    },
                ),
            )
            text
        }
    }

    suspend fun deleteDocument(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val store = reloadLocked()
            val document = store.documents.firstOrNull { it.id == id } ?: return@withLock
            // Metadata first: if the replace fails, the document and its text stay consistent.
            persistLocked(store.copy(documents = store.documents.filterNot { it.id == id }))
            // A failed file delete leaves an unreferenced file that the next load sweeps up.
            runCatching { files.delete(File(textDir, document.fileName)) }
        }
    }

    suspend fun createCollection(name: String): KnowledgeCollection? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val store = reloadLocked()
            val clean = name.trim()
            if (clean.isEmpty()) return@withLock null
            val (id, updated) = findOrCreateCollectionLocked(store, clean)
            persistLocked(updated)
            updated.collections.firstOrNull { it.id == id }
        }
    }

    suspend fun deleteCollection(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val store = reloadLocked()
            persistLocked(
                store.copy(
                    collections = store.collections.filterNot { it.id == id },
                    documents = store.documents.map {
                        if (it.collectionId == id) it.copy(collectionId = null) else it
                    },
                ),
            )
        }
    }

    suspend fun assignCollection(documentId: String, collectionId: String?) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val store = reloadLocked()
                val valid = collectionId?.takeIf { id -> store.collections.any { it.id == id } }
                persistLocked(
                    store.copy(
                        documents = store.documents.map {
                            if (it.id == documentId) it.copy(collectionId = valid) else it
                        },
                    ),
                )
            }
        }

    suspend fun saveNote(id: String?, title: String, body: String): KnowledgeNote? =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val cleanBody = body.trim()
                if (cleanBody.isEmpty()) return@withLock null
                val cleanTitle = title.trim().ifEmpty { KnowledgeText.deriveTitle(cleanBody) }
                val store = reloadLocked()
                val existing = id?.let { noteId -> store.notes.firstOrNull { it.id == noteId } }
                val note = if (existing != null) {
                    existing.copy(title = cleanTitle, body = cleanBody, updatedAt = clock.millis())
                } else {
                    KnowledgeNote(
                        id = UUID.randomUUID().toString(),
                        title = cleanTitle,
                        body = cleanBody,
                        updatedAt = clock.millis(),
                    )
                }
                val notes = if (existing != null) {
                    store.notes.map { if (it.id == note.id) note else it }
                } else {
                    store.notes + note
                }
                persistLocked(store.copy(notes = notes))
                note
            }
        }

    suspend fun deleteNote(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val store = reloadLocked()
            persistLocked(store.copy(notes = store.notes.filterNot { it.id == id }))
        }
    }

    suspend fun setNoteCompleted(id: String, completed: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val store = reloadLocked()
            persistLocked(
                store.copy(
                    notes = store.notes.map { note ->
                        if (note.id == id) note.copy(completed = completed) else note
                    },
                ),
            )
        }
    }

    suspend fun addLearning(
        title: String,
        body: String,
        sourceTitle: String?,
    ): KnowledgeLearning? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cleanBody = body.trim()
            if (cleanBody.isEmpty()) return@withLock null
            val learning = KnowledgeLearning(
                id = UUID.randomUUID().toString(),
                title = title.trim().ifEmpty { KnowledgeText.deriveTitle(cleanBody) },
                body = cleanBody,
                sourceTitle = sourceTitle?.trim()?.ifEmpty { null },
                createdAt = clock.millis(),
            )
            val store = reloadLocked()
            persistLocked(store.copy(learnings = store.learnings + learning))
            learning
        }
    }

    suspend fun deleteLearning(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val store = reloadLocked()
            persistLocked(store.copy(learnings = store.learnings.filterNot { it.id == id }))
        }
    }

    suspend fun search(query: String): List<KnowledgeHit> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.isEmpty()) return@withContext emptyList()
        mutex.withLock {
            val store = reloadLocked()
            val documents = store.documents.mapNotNull { document ->
                val file = File(textDir, document.fileName)
                if (!file.isFile) return@mapNotNull null
                val text = runCatching { files.read(file) }.getOrNull()
                if (text.isNullOrEmpty()) null else document to text
            }
            KnowledgeSearch.search(needle, documents, store.notes, store.learnings)
        }
    }

    private fun findOrCreateCollectionLocked(
        store: KnowledgeStore,
        name: String,
    ): Pair<String, KnowledgeStore> {
        val clean = name.trim()
        val existing = store.collections.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (existing != null) return existing.id to store
        val created = KnowledgeCollection(
            id = UUID.randomUUID().toString(),
            name = clean,
            createdAt = clock.millis(),
        )
        return created.id to store.copy(collections = store.collections + created)
    }

    private fun readLimited(stream: InputStream): ReadOutcome {
        return try {
            val reader = stream.bufferedReader()
            val buffer = CharArray(DEFAULT_BUFFER_SIZE)
            val builder = StringBuilder()
            var total = 0
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                total += read
                if (total > KnowledgeText.MAX_CHARS) return ReadOutcome.TooLarge
                builder.append(buffer, 0, read)
            }
            ReadOutcome.Text(builder.toString())
        } catch (_: Exception) {
            ReadOutcome.Unreadable
        }
    }

    private sealed interface ReadOutcome {
        data class Text(val value: String) : ReadOutcome

        data object TooLarge : ReadOutcome

        data object Unreadable : ReadOutcome
    }

    private companion object {
        /** One lock per store directory so multiple repository objects serialize their writes. */
        val locks = ConcurrentHashMap<String, Mutex>()
    }
}
