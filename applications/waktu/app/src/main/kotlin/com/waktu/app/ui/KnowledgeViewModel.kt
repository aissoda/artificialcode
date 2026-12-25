package com.waktu.app.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.waktu.app.R
import com.waktu.app.data.knowledge.KnowledgeHit
import com.waktu.app.data.knowledge.GlobalKnowledgeSearch
import com.waktu.app.data.knowledge.KnowledgeDestination
import com.waktu.app.data.knowledge.KnowledgeDestinationTarget
import com.waktu.app.data.knowledge.PlannerSearchEntry
import com.waktu.app.data.knowledge.QuranSearchEntry
import com.waktu.app.data.knowledge.KnowledgeImportFailure
import com.waktu.app.data.knowledge.KnowledgeImportResult
import com.waktu.app.data.knowledge.KnowledgeNoteFilter
import com.waktu.app.data.knowledge.KnowledgeRepository
import com.waktu.app.data.knowledge.KnowledgeStorageException
import com.waktu.app.data.knowledge.KnowledgeStore
import com.waktu.app.data.preferences.DataStoreKnowledgeOrderStore
import com.waktu.app.data.preferences.KnowledgeOrderStore
import com.waktu.app.data.preferences.KnowledgePaneOrder
import com.waktu.app.data.preferences.PlannerStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.xml.parsers.DocumentBuilderFactory

enum class KnowledgePane {
    LANDING,
    RECENTS,
    BROWSE,
    LEARNINGS,
    BAITULHIKMAH,
    MUKTAYAT,
    NOTES,
    SEARCH,
    ;

    companion object {
        /** Landing panes in their default chronological order. */
        val landingPanes: List<KnowledgePane> = listOf(
            RECENTS,
            BROWSE,
            BAITULHIKMAH,
            LEARNINGS,
            NOTES,
            MUKTAYAT,
        )
    }
}

data class KnowledgeUiState(
    val loaded: Boolean = false,
    val loadFailed: Boolean = false,
    val store: KnowledgeStore = KnowledgeStore(),
    val pane: KnowledgePane = KnowledgePane.LANDING,
    val returnToSearch: Boolean = false,
    val query: String = "",
    val results: List<com.waktu.app.data.knowledge.GlobalKnowledgeHit> = emptyList(),
    val searching: Boolean = false,
    val listLayout: Boolean = false,
    val paneOrder: List<KnowledgePane> = KnowledgePane.landingPanes,
    val collectionFilter: String? = null,
    val noteFilter: KnowledgeNoteFilter = KnowledgeNoteFilter.ALL,
    val readerDocumentId: String? = null,
    val readerTitle: String? = null,
    val readerText: String? = null,
    val readerLoading: Boolean = false,
    val messageRes: Int? = null,
    val messageArg: String? = null,
    val busy: Boolean = false,
)

class KnowledgeViewModel(
    private val application: Application,
    private val orderStore: KnowledgeOrderStore = DataStoreKnowledgeOrderStore(application),
) : ViewModel() {
    private val repository = KnowledgeRepository(application)
    private val plannerStore = PlannerStore(application)
    private var plannerEntries: List<PlannerSearchEntry> = emptyList()
    private val quranChapters: List<QuranSearchEntry> = loadQuranChapters(application)
    private val _state = MutableStateFlow(KnowledgeUiState())
    val state: StateFlow<KnowledgeUiState> = _state.asStateFlow()
    private var searchJob: Job? = null
    private val destinations = listOf(
        KnowledgeDestination("home", application.getString(R.string.home_greeting), KnowledgeDestinationTarget.HOME),
        KnowledgeDestination("quran", application.getString(R.string.tab_qiraah), KnowledgeDestinationTarget.QURAN),
        KnowledgeDestination("salah", application.getString(R.string.tab_salah), KnowledgeDestinationTarget.SALAH),
        KnowledgeDestination("settings", application.getString(R.string.tab_settings), KnowledgeDestinationTarget.SETTINGS),
        KnowledgeDestination("muktayat", application.getString(R.string.knowledge_pane_muktayat), KnowledgeDestinationTarget.MUKTAYAT),
        KnowledgeDestination("notes", application.getString(R.string.knowledge_pane_notes), KnowledgeDestinationTarget.NOTES),
        KnowledgeDestination("planner", application.getString(R.string.agenda), KnowledgeDestinationTarget.PLANNER),
    )

    init {
        viewModelScope.launch {
            try {
                repository.load()
                _state.update { it.copy(loaded = true) }
            } catch (_: KnowledgeStorageException) {
                _state.update {
                    it.copy(
                        loaded = true,
                        loadFailed = true,
                        messageRes = R.string.knowledge_store_unreadable,
                    )
                }
            }
        }
        viewModelScope.launch {
            orderStore.order.collect { stored ->
                val known = KnowledgePane.landingPanes.map { it.name }
                val order = KnowledgePaneOrder.normalize(
                    raw = stored.joinToString(","),
                    known = known,
                ).mapNotNull { name -> KnowledgePane.landingPanes.firstOrNull { it.name == name } }
                _state.update { it.copy(paneOrder = order) }
            }
        }
        viewModelScope.launch {
            repository.store.collect { store ->
                _state.update { current ->
                    val title = current.readerDocumentId
                        ?.let { id -> store.documents.firstOrNull { it.id == id }?.title }
                    current.copy(store = store, readerTitle = title)
                }
            }
        }
        viewModelScope.launch {
            plannerStore.allEntries().collect { entries ->
                plannerEntries = entries.map { (date, item) ->
                    PlannerSearchEntry(item.id, item.title, date.toString())
                }
            }
        }
    }

    fun openPane(pane: KnowledgePane) {
        _state.update {
            val fromSearch = it.pane == KnowledgePane.SEARCH &&
                pane in setOf(KnowledgePane.NOTES, KnowledgePane.MUKTAYAT)
            it.copy(
                pane = pane,
                returnToSearch = fromSearch,
                readerDocumentId = null,
                readerTitle = null,
                readerText = null,
                results = if (pane == KnowledgePane.SEARCH || fromSearch) it.results else emptyList(),
                query = if (pane == KnowledgePane.SEARCH || fromSearch) it.query else "",
                collectionFilter = if (pane == KnowledgePane.BROWSE) it.collectionFilter else null,
            )
        }
    }

    fun back() {
        val current = _state.value
        when {
            current.readerDocumentId != null -> closeReader()
            current.returnToSearch -> _state.update {
                it.copy(pane = KnowledgePane.SEARCH, returnToSearch = false)
            }
            current.pane != KnowledgePane.LANDING -> openPane(KnowledgePane.LANDING)
        }
    }

    fun toggleLayout() {
        _state.update { it.copy(listLayout = !it.listLayout) }
    }

    fun movePane(from: Int, to: Int) {
        val current = _state.value.paneOrder
        val reordered = reorderPanes(current, from, to)
        if (reordered == current) return
        _state.update { it.copy(paneOrder = reordered) }
        viewModelScope.launch { orderStore.save(reordered.map { it.name }) }
    }

    fun setQuery(query: String) {
        _state.update {
            it.copy(
                query = query,
                pane = if (query.isBlank()) KnowledgePane.LANDING else KnowledgePane.SEARCH,
                results = if (query.isBlank()) emptyList() else it.results,
                searching = query.isNotBlank(),
            )
        }
        searchJob?.cancel()
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(250)
            try {
                val hits = GlobalKnowledgeSearch.search(
                    query = query,
                    content = repository.search(query),
                    destinations = destinations,
                    quranChapters = quranChapters,
                    plannerEntries = plannerEntries,
                )
                _state.update {
                    if (it.query == query) it.copy(results = hits, searching = false) else it
                }
            } catch (_: KnowledgeStorageException) {
                _state.update {
                    if (it.query == query) {
                        it.copy(
                            results = emptyList(),
                            searching = false,
                            messageRes = R.string.knowledge_storage_failed,
                        )
                    } else {
                        it
                    }
                }
            }
        }
    }

    fun clearSearch() = setQuery("")

    fun selectCollection(filter: String?) {
        _state.update { it.copy(collectionFilter = filter) }
    }

    fun createCollection(name: String) = mutate {
        repository.createCollection(name)
        _state.update { it.copy(messageRes = R.string.knowledge_collection_created) }
    }

    fun deleteCollection(id: String) = mutate {
        repository.deleteCollection(id)
        _state.update {
            it.copy(
                collectionFilter = if (it.collectionFilter == id) null else it.collectionFilter,
            )
        }
    }

    fun assignCollection(documentId: String, collectionId: String?) = mutate {
        repository.assignCollection(documentId, collectionId)
    }

    fun import(uris: List<Uri>, shelfName: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            var imported = 0
            var failure: KnowledgeImportFailure? = null
            for (uri in uris) {
                val name = displayName(uri)
                val mime = runCatching { application.contentResolver.getType(uri) }.getOrNull()
                val result = repository.import(
                    fileName = name,
                    mimeType = mime,
                    collectionId = if (shelfName == null) {
                        _state.value.collectionFilter?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    },
                    shelfName = shelfName,
                ) {
                    runCatching { application.contentResolver.openInputStream(uri) }.getOrNull()
                }
                when (result) {
                    is KnowledgeImportResult.Success -> imported++
                    is KnowledgeImportResult.Failure -> if (failure == null) failure = result.reason
                }
            }
            _state.update {
                it.copy(
                    busy = false,
                    messageRes = when {
                        imported > 0 -> R.string.knowledge_imported_count
                        failure != null -> failureRes(failure!!)
                        else -> R.string.knowledge_error_generic
                    },
                    messageArg = if (imported > 0) imported.toString() else null,
                )
            }
        }
    }

    fun openDocument(id: String) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    readerDocumentId = id,
                    readerTitle = it.store.documents.firstOrNull { doc -> doc.id == id }?.title,
                    readerText = null,
                    readerLoading = true,
                )
            }
            try {
                val text = repository.openDocument(id)
                _state.update {
                    if (it.readerDocumentId == id) {
                        it.copy(readerText = text, readerLoading = false)
                    } else {
                        it
                    }
                }
            } catch (_: KnowledgeStorageException) {
                _state.update {
                    it.copy(
                        readerDocumentId = null,
                        readerTitle = null,
                        readerText = null,
                        readerLoading = false,
                        messageRes = R.string.knowledge_storage_failed,
                    )
                }
            }
        }
    }

    fun closeReader() {
        _state.update {
            it.copy(
                readerDocumentId = null,
                readerTitle = null,
                readerText = null,
                readerLoading = false,
            )
        }
    }

    fun deleteDocument(id: String) = mutate {
        repository.deleteDocument(id)
        _state.update {
            if (it.readerDocumentId == id) {
                it.copy(readerDocumentId = null, readerTitle = null, readerText = null)
            } else {
                it
            }
        }
    }

    fun saveNote(id: String?, title: String, body: String) = mutate {
        val note = repository.saveNote(id, title, body)
        if (note == null) {
            _state.update { it.copy(messageRes = R.string.knowledge_error_generic) }
        }
    }

    fun deleteNote(id: String) = mutate { repository.deleteNote(id) }

    fun setNoteFilter(filter: KnowledgeNoteFilter) {
        _state.update { it.copy(noteFilter = filter) }
    }

    fun setNoteCompleted(id: String, completed: Boolean) = mutate {
        repository.setNoteCompleted(id, completed)
    }

    fun addLearning(title: String, body: String, sourceTitle: String?) = mutate {
        val learning = repository.addLearning(title, body, sourceTitle)
        if (learning == null) {
            _state.update { it.copy(messageRes = R.string.knowledge_error_generic) }
        }
    }

    fun deleteLearning(id: String) = mutate { repository.deleteLearning(id) }

    /** Retries the initial read after the user resolves a storage problem outside the app. */
    fun reload() {
        _state.update { it.copy(loaded = false, loadFailed = false) }
        viewModelScope.launch {
            try {
                repository.load()
                _state.update { it.copy(loaded = true) }
            } catch (_: KnowledgeStorageException) {
                _state.update {
                    it.copy(
                        loaded = true,
                        loadFailed = true,
                        messageRes = R.string.knowledge_store_unreadable,
                    )
                }
            }
        }
    }

    private fun mutate(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (_: KnowledgeStorageException) {
                _state.update { it.copy(messageRes = R.string.knowledge_storage_failed) }
            }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(messageRes = null, messageArg = null) }
    }

    private fun displayName(uri: Uri): String? = runCatching {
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

    private fun failureRes(reason: KnowledgeImportFailure): Int = when (reason) {
        KnowledgeImportFailure.EMPTY -> R.string.knowledge_import_failed_empty
        KnowledgeImportFailure.TOO_LARGE -> R.string.knowledge_import_failed_too_large
        KnowledgeImportFailure.UNREADABLE -> R.string.knowledge_import_failed_unreadable
        KnowledgeImportFailure.UNSUPPORTED -> R.string.knowledge_import_failed_unsupported
        KnowledgeImportFailure.STORAGE -> R.string.knowledge_import_failed_storage
    }

    companion object {
        private fun loadQuranChapters(application: Application): List<QuranSearchEntry> =
            runCatching {
                application.assets.open("quran/quran-data.xml").use { input ->
                    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(input)
                    val nodes = doc.getElementsByTagName("sura")
                    List(nodes.length) { index ->
                        val element = nodes.item(index) as org.w3c.dom.Element
                        QuranSearchEntry((index + 1).toString(), element.getAttribute("tname"), index + 1)
                    }
                }
            }.getOrDefault(emptyList())

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as Application
                KnowledgeViewModel(application)
            }
        }
    }
}

/** Pure landing-pane move shared by drag, accessibility actions and tests. */
internal fun reorderPanes(
    order: List<KnowledgePane>,
    from: Int,
    to: Int,
): List<KnowledgePane> {
    if (from !in order.indices || to !in order.indices || from == to) return order
    return order.toMutableList().apply { add(to, removeAt(from)) }
}
