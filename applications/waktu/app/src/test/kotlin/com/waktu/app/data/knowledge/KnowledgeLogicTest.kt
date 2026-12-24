package com.waktu.app.data.knowledge

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeLogicTest {
    @Test
    fun `note filters preserve all notes and separate completion states`() {
        val notes = listOf(
            KnowledgeNote("open", "Open", "body", 1L),
            KnowledgeNote("done", "Done", "body", 2L, completed = true),
        )

        assertEquals(notes, KnowledgeNoteFilters.apply(notes, KnowledgeNoteFilter.ALL))
        assertEquals(listOf(notes[0]), KnowledgeNoteFilters.apply(notes, KnowledgeNoteFilter.OPEN))
        assertEquals(listOf(notes[1]), KnowledgeNoteFilters.apply(notes, KnowledgeNoteFilter.COMPLETED))
    }
    @Test
    fun `global search indexes app destinations and content with stable targets`() {
        val hits = GlobalKnowledgeSearch.search(
            query = "notes",
            content = emptyList(),
            destinations = listOf(
                KnowledgeDestination("notes", "Notes", KnowledgeDestinationTarget.NOTES),
                KnowledgeDestination("quran", "Quran", KnowledgeDestinationTarget.QURAN),
            ),
        )

        assertEquals(1, hits.size)
        assertEquals(KnowledgeHitKind.DESTINATION, hits.single().kind)
        assertEquals(KnowledgeDestinationTarget.NOTES, hits.single().target)
    }

    @Test
    fun `global search ignores blank input and matches unicode case insensitively`() {
        val destination = KnowledgeDestination("dua", "Doa الْفَجْر", KnowledgeDestinationTarget.QURAN)

        assertTrue(GlobalKnowledgeSearch.search("   ", emptyList(), listOf(destination)).isEmpty())
        assertEquals(
            "dua",
            GlobalKnowledgeSearch.search("الْفَجْر", emptyList(), listOf(destination)).single().id,
        )
    }

    @Test
    fun `global search returns direct quran and planner targets`() {
        val quranHits = GlobalKnowledgeSearch.search(
            query = "kahf",
            content = emptyList(),
            destinations = emptyList(),
            quranChapters = listOf(QuranSearchEntry("18", "Al-Kahf", 17)),
        )

        assertEquals(KnowledgeDestinationTarget.QURAN, quranHits.single().target)
        assertEquals("17", quranHits.single().targetId)

        val plannerHits = GlobalKnowledgeSearch.search(
            query = "review",
            content = emptyList(),
            destinations = emptyList(),
            plannerEntries = listOf(PlannerSearchEntry("p1", "Kahf review", "2026-12-24")),
        )
        assertEquals(KnowledgeDestinationTarget.PLANNER, plannerHits.single().target)
        assertEquals("2026-12-24|p1", plannerHits.single().targetId)
    }

    @Test
    fun normalizingTextStandardizesLineEndingsAndTrimsEdges() {
        val raw = "\r\n  baris satu\r\nbaris dua\r  "

        assertEquals("baris satu\nbaris dua", KnowledgeText.normalize(raw))
    }

    @Test
    fun onlyPlainTextIsAccepted() {
        assertTrue(KnowledgeText.isSupported("text/plain", "notes.txt"))
        assertTrue(KnowledgeText.isSupported("text/markdown", "notes.md"))
        assertTrue(KnowledgeText.isSupported("application/octet-stream", "notes.txt"))
        assertTrue(KnowledgeText.isSupported(null, "NOTES.TXT"))
        assertFalse(KnowledgeText.isSupported("application/pdf", "book.pdf"))
        assertFalse(KnowledgeText.isSupported(null, "book.pdf"))
    }

    @Test
    fun titlesComeFromFileNamesAndBodies() {
        assertEquals("Riyad us Salihin", KnowledgeText.titleFrom("Riyad_us_Salihin.txt"))
        assertEquals("Notes", KnowledgeText.titleFrom("/tmp/Notes.md"))
        assertEquals("Untitled", KnowledgeText.titleFrom(null))
        assertEquals("Bab Satu", KnowledgeText.deriveTitle("\n\n  Bab Satu\nisi kandungan"))
        assertEquals("Untitled", KnowledgeText.deriveTitle("   \n "))
    }

    @Test
    fun previewsCollapseWhitespaceAndRespectLimits() {
        assertEquals("a b c", KnowledgeText.preview(" a \n\t b   c "))
        val long = "x".repeat(200)
        val preview = KnowledgeText.preview(long, limit = 20)
        assertEquals(21, preview.length)
        assertTrue(preview.endsWith("…"))
    }

    @Test
    fun snippetsCenterOnTheFirstCaseInsensitiveMatch() {
        val text = "Pengenalan. Ilmu yang bermanfaat adalah cahaya. Penutup."
        val snippet = KnowledgeSearch.snippet(text, "bermanfaat", window = 20)

        assertNotNull(snippet)
        assertTrue(snippet!!.contains("bermanfaat"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
        assertNull(KnowledgeSearch.snippet(text, "tidak-ada"))
        assertNull(KnowledgeSearch.snippet(text, "   "))
    }

    @Test
    fun searchFindsDocumentsNotesAndLearningsWithinTheLimit() {
        val document = KnowledgeDocument(
            id = "doc-1",
            title = "Kitab Ilmu",
            fileName = "doc-1.txt",
            importedAt = 1L,
            charCount = 40,
        )
        val note = KnowledgeNote("note-1", "Nota solat", "Solat adalah tiang agama.", 2L)
        val learning = KnowledgeLearning(
            id = "learn-1",
            title = "Adab belajar",
            body = "Mulakan dengan niat yang ikhlas.",
            sourceTitle = "Kitab Ilmu",
            createdAt = 3L,
        )
        val documents = listOf(
            document to "Bab pertama menerangkan ilmu dan amal.",
            document.copy(id = "doc-2", title = "Tanpa padanan") to "Tiada kaitan.",
        )

        val hits = KnowledgeSearch.search("ilmu", documents, listOf(note), listOf(learning))

        assertEquals(2, hits.size)
        assertEquals(KnowledgeHitKind.DOCUMENT, hits[0].kind)
        assertEquals(KnowledgeHitKind.LEARNING, hits[1].kind)
        assertEquals("Kitab Ilmu", hits[1].sourceTitle)

        val limited = KnowledgeSearch.search(
            query = "ilmu",
            documents = documents,
            notes = listOf(note),
            learnings = listOf(learning),
            limit = 1,
        )
        assertEquals(1, limited.size)
        assertTrue(KnowledgeSearch.search("", documents, listOf(note), listOf(learning)).isEmpty())
    }

    @Test
    fun notesAndLearningsMatchByTitleEvenWithoutBodyText() {
        val note = KnowledgeNote("n", "Zakat fitrah", "Ringkasan ringkas.", 1L)
        val learning = KnowledgeLearning("l", "Puasa sunat", "Ringkasan.", null, 2L)

        val hits = KnowledgeSearch.search("zakat", emptyList(), listOf(note), listOf(learning))

        assertEquals(1, hits.size)
        assertEquals(KnowledgeHitKind.NOTE, hits[0].kind)
        assertEquals("Ringkasan ringkas.", hits[0].snippet)
    }

    @Test
    fun storeSerializationRoundTripsAllCollections() {
        val store = KnowledgeStore(
            documents = listOf(
                KnowledgeDocument("d", "Satu", null, "d.txt", 10L, 12L, 30),
            ),
            collections = listOf(KnowledgeCollection("c", "BaitulHikmah", 1L)),
            notes = listOf(KnowledgeNote("n", "Nota", "Isi", 2L)),
            learnings = listOf(KnowledgeLearning("l", "Belajar", "Isi", "Satu", 3L)),
        )
        val json = Json { ignoreUnknownKeys = true }

        val decoded = json.decodeFromString(
            KnowledgeStore.serializer(),
            json.encodeToString(KnowledgeStore.serializer(), store),
        )

        assertEquals(store, decoded)
    }
}
