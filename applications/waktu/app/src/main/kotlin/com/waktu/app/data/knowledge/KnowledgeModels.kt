package com.waktu.app.data.knowledge

import kotlinx.serialization.Serializable

@Serializable
data class KnowledgeDocument(
    val id: String,
    val title: String,
    val collectionId: String? = null,
    val fileName: String,
    val importedAt: Long,
    val lastOpenedAt: Long? = null,
    val charCount: Int = 0,
)

@Serializable
data class KnowledgeCollection(
    val id: String,
    val name: String,
    val createdAt: Long,
)

@Serializable
data class KnowledgeNote(
    val id: String,
    val title: String,
    val body: String,
    val updatedAt: Long,
    val completed: Boolean = false,
)

@Serializable
data class KnowledgeLearning(
    val id: String,
    val title: String,
    val body: String,
    val sourceTitle: String? = null,
    val createdAt: Long,
)

@Serializable
data class KnowledgeStore(
    val version: Int = 1,
    val documents: List<KnowledgeDocument> = emptyList(),
    val collections: List<KnowledgeCollection> = emptyList(),
    val notes: List<KnowledgeNote> = emptyList(),
    val learnings: List<KnowledgeLearning> = emptyList(),
)

enum class KnowledgeImportFailure {
    EMPTY,
    TOO_LARGE,
    UNREADABLE,
    UNSUPPORTED,
    STORAGE,
}

sealed interface KnowledgeImportResult {
    data class Success(val document: KnowledgeDocument) : KnowledgeImportResult

    data class Failure(val reason: KnowledgeImportFailure) : KnowledgeImportResult
}

enum class KnowledgeHitKind {
    DOCUMENT,
    NOTE,
    LEARNING,
    DESTINATION,
}

data class KnowledgeHit(
    val kind: KnowledgeHitKind,
    val id: String,
    val title: String,
    val snippet: String,
    val sourceTitle: String? = null,
)

enum class KnowledgeDestinationTarget {
    HOME,
    QURAN,
    SALAH,
    SETTINGS,
    MUKTAYAT,
    NOTES,
    PLANNER,
}

data class KnowledgeDestination(
    val id: String,
    val title: String,
    val target: KnowledgeDestinationTarget,
)

data class GlobalKnowledgeHit(
    val kind: KnowledgeHitKind,
    val id: String,
    val title: String,
    val snippet: String,
    val sourceTitle: String? = null,
    val target: KnowledgeDestinationTarget? = null,
    val targetId: String? = null,
)

data class QuranSearchEntry(val id: String, val title: String, val number: Int)

data class PlannerSearchEntry(val id: String, val title: String, val date: String)

object GlobalKnowledgeSearch {
    const val DEFAULT_LIMIT = 60

    fun search(
        query: String,
        content: List<KnowledgeHit>,
        destinations: List<KnowledgeDestination>,
        quranChapters: List<QuranSearchEntry> = emptyList(),
        plannerEntries: List<PlannerSearchEntry> = emptyList(),
        limit: Int = DEFAULT_LIMIT,
    ): List<GlobalKnowledgeHit> {
        val needle = query.trim()
        if (needle.isEmpty() || limit <= 0) return emptyList()
        val results = ArrayList<GlobalKnowledgeHit>(limit)
        content.forEach { hit ->
            if (results.size >= limit) return@forEach
            if (hit.title.contains(needle, ignoreCase = true) ||
                hit.snippet.contains(needle, ignoreCase = true)
            ) {
                results += GlobalKnowledgeHit(
                    kind = hit.kind,
                    id = hit.id,
                    title = hit.title,
                    snippet = hit.snippet,
                    sourceTitle = hit.sourceTitle,
                )
            }
        }
        destinations.forEach { destination ->
            if (results.size >= limit) return@forEach
            if (destination.title.contains(needle, ignoreCase = true)) {
                results += GlobalKnowledgeHit(
                    kind = KnowledgeHitKind.DESTINATION,
                    id = destination.id,
                    title = destination.title,
                    snippet = destination.title,
                    target = destination.target,
                )
            }
        }
        quranChapters.forEach { chapter ->
            if (results.size >= limit) return@forEach
            if (chapter.title.contains(needle, ignoreCase = true) ||
                chapter.number.toString() == needle
            ) {
                results += GlobalKnowledgeHit(
                    kind = KnowledgeHitKind.DESTINATION,
                    id = chapter.id,
                    title = chapter.title,
                    snippet = chapter.title,
                    target = KnowledgeDestinationTarget.QURAN,
                    targetId = chapter.number.toString(),
                )
            }
        }
        plannerEntries.forEach { entry ->
            if (results.size >= limit) return@forEach
            if (entry.title.contains(needle, ignoreCase = true)) {
                results += GlobalKnowledgeHit(
                    kind = KnowledgeHitKind.DESTINATION,
                    id = entry.id,
                    title = entry.title,
                    snippet = "${entry.date} · ${entry.title}",
                    target = KnowledgeDestinationTarget.PLANNER,
                    targetId = "${entry.date}|${entry.id}",
                )
            }
        }
        return results
    }
}

/**
 * Pure text rules shared by import and search. Kept free of Android types so the behaviour
 * can be tested on the JVM.
 */
object KnowledgeText {
    const val MAX_CHARS = 2_000_000
    private const val PREVIEW_CHARS = 140
    private const val TITLE_CHARS = 60

    fun normalize(raw: String): String =
        raw.replace("\r\n", "\n").replace('\r', '\n').trim()

    /** Plain text only. Anything richer would need extraction we do not ship in this release. */
    fun isSupported(mimeType: String?, fileName: String?): Boolean {
        val mime = mimeType?.lowercase().orEmpty()
        if (mime.startsWith("text/")) return true
        if (mime.isEmpty() || mime == "application/octet-stream") {
            val name = fileName?.lowercase().orEmpty()
            return name.endsWith(".txt") || name.endsWith(".md")
        }
        return false
    }

    fun titleFrom(fileName: String?): String {
        val base = fileName
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.trim()
            .orEmpty()
        return base.ifEmpty { "Untitled" }.take(TITLE_CHARS)
    }

    fun deriveTitle(body: String): String {
        val firstLine = body.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        return firstLine.take(TITLE_CHARS).ifEmpty { "Untitled" }
    }

    fun preview(text: String, limit: Int = PREVIEW_CHARS): String {
        val collapsed = text.replace(Regex("\\s+"), " ").trim()
        return if (collapsed.length <= limit) collapsed else collapsed.take(limit).trimEnd() + "…"
    }
}

object KnowledgeSearch {
    const val DEFAULT_LIMIT = 60

    fun snippet(text: String, query: String, window: Int = 70): String? {
        val needle = query.trim()
        if (needle.isEmpty()) return null
        val index = text.indexOf(needle, ignoreCase = true)
        if (index < 0) return null
        val start = (index - window / 2).coerceAtLeast(0)
        val end = (index + needle.length + window / 2).coerceAtMost(text.length)
        val core = text.substring(start, end).replace(Regex("\\s+"), " ").trim()
        return buildString {
            if (start > 0) append('…')
            append(core)
            if (end < text.length) append('…')
        }
    }

    fun search(
        query: String,
        documents: List<Pair<KnowledgeDocument, String>>,
        notes: List<KnowledgeNote>,
        learnings: List<KnowledgeLearning>,
        limit: Int = DEFAULT_LIMIT,
    ): List<KnowledgeHit> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val hits = mutableListOf<KnowledgeHit>()

        for ((document, text) in documents) {
            if (hits.size >= limit) return hits
            val bodySnippet = snippet(text, needle)
            val titleMatches = document.title.contains(needle, ignoreCase = true)
            if (bodySnippet == null && !titleMatches) continue
            hits += KnowledgeHit(
                kind = KnowledgeHitKind.DOCUMENT,
                id = document.id,
                title = document.title,
                snippet = bodySnippet ?: KnowledgeText.preview(text),
            )
        }

        for (note in notes.sortedByDescending { it.updatedAt }) {
            if (hits.size >= limit) return hits
            val bodySnippet = snippet(note.body, needle)
            val titleMatches = note.title.contains(needle, ignoreCase = true)
            if (bodySnippet == null && !titleMatches) continue
            hits += KnowledgeHit(
                kind = KnowledgeHitKind.NOTE,
                id = note.id,
                title = note.title,
                snippet = bodySnippet ?: KnowledgeText.preview(note.body),
            )
        }

        for (learning in learnings.sortedByDescending { it.createdAt }) {
            if (hits.size >= limit) return hits
            val bodySnippet = snippet(learning.body, needle)
            val titleMatches = learning.title.contains(needle, ignoreCase = true)
            val sourceMatches = learning.sourceTitle?.contains(needle, ignoreCase = true) == true
            if (bodySnippet == null && !titleMatches && !sourceMatches) continue
            hits += KnowledgeHit(
                kind = KnowledgeHitKind.LEARNING,
                id = learning.id,
                title = learning.title,
                snippet = bodySnippet ?: KnowledgeText.preview(learning.body),
                sourceTitle = learning.sourceTitle,
            )
        }

        return hits
    }
}

enum class KnowledgeNoteFilter {
    ALL,
    OPEN,
    COMPLETED,
}

object KnowledgeNoteFilters {
    fun apply(notes: List<KnowledgeNote>, filter: KnowledgeNoteFilter): List<KnowledgeNote> =
        when (filter) {
            KnowledgeNoteFilter.ALL -> notes
            KnowledgeNoteFilter.OPEN -> notes.filterNot { it.completed }
            KnowledgeNoteFilter.COMPLETED -> notes.filter { it.completed }
        }
}
