package com.waktu.app.data.knowledge

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KnowledgeRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val clock = Clock.fixed(Instant.ofEpochMilli(1_000), ZoneOffset.UTC)

    @Test
    fun corruptStoreFailsClosedAndKeepsExistingBytes() {
        val root = newRoot()
        val storeFile = File(root, "store.json")
        storeFile.writeText("{broken")
        val repo = repo(root)

        assertFails { runBlocking { repo.load() } }
        assertFails { runBlocking { repo.saveNote(null, "Baru", "Isi") } }
        val importResult = runBlocking {
            repo.import("note.txt", "text/plain", null) { "hello".byteInputStream() }
        }
        assertEquals(
            KnowledgeImportFailure.STORAGE,
            (importResult as KnowledgeImportResult.Failure).reason,
        )
        assertEquals("{broken", storeFile.readText())

        // A second instance must not silently treat the corrupt file as empty.
        assertFails { runBlocking { repo(root).load() } }
        assertEquals("{broken", storeFile.readText())
    }

    // Unknown fields are ignored, not preserved. This proves the known note stays readable; it
    // does not promise that unknown fields survive a later write.
    @Test
    fun unknownFieldsDoNotHideKnownLegacyNotes() {
        val root = newRoot()
        File(root, "store.json").writeText(
            """
            {"version":1,
             "notes":[{"id":"legacy","title":"Legacy","body":"Kekal","updatedAt":1}],
             "futureField":{"kept":true}}
            """.trimIndent(),
        )
        val repo = repo(root)

        runBlocking { repo.load() }

        assertEquals(1, repo.store.value.notes.size)
        assertEquals("Legacy", repo.store.value.notes.single().title)
        assertEquals("Kekal", repo.store.value.notes.single().body)
    }

    @Test
    fun failedReplaceKeepsPreviousStoreAndLeavesNoTempFile() {
        val root = newRoot()
        val ops = FailingKnowledgeFileOps()
        val repo = repo(root, ops)
        runBlocking {
            repo.load()
            repo.saveNote(null, "Pertama", "satu")
        }
        val before = File(root, "store.json").readText()
        ops.failReplace = true

        assertFails { runBlocking { repo.saveNote(null, "Kedua", "dua") } }

        assertEquals(before, File(root, "store.json").readText())
        assertFalse(File(root, "store.json.tmp").exists())
        val reopened = repo(root)
        runBlocking { reopened.load() }
        assertEquals(listOf("Pertama"), reopened.store.value.notes.map { it.title })
    }

    @Test
    fun fallbackFromSoleBackupKeepsMetadataWhenPublishFails() {
        val root = newRoot()
        val legacy = legacyJson()
        File(root, "store.json.bak").writeText(legacy)
        val repo = repo(root, ReplacingKnowledgeFileOps(failingFallbackReplacer()))
        runBlocking { repo.load() }
        assertEquals("Legacy", repo.store.value.notes.single().title)

        assertFails { runBlocking { repo.saveNote(null, "Baru", "isi") } }

        // The sole backup must survive a failed install, byte for byte.
        assertEquals(legacy, File(root, "store.json.bak").readText())
        assertFalse(File(root, "store.json").exists())
        val reopened = repo(root)
        runBlocking { reopened.load() }
        assertEquals(listOf("Legacy"), reopened.store.value.notes.map { it.title })
    }

    @Test
    fun fallbackFromSoleBackupInstallsPrimaryWhenRenameWorks() {
        val root = newRoot()
        File(root, "store.json.bak").writeText(legacyJson())
        val repo = repo(
            root,
            ReplacingKnowledgeFileOps(
                KnowledgeStoreReplacer(
                    atomicMove = { source, target ->
                        throw AtomicMoveNotSupportedException(source.path, target.path, "forced")
                    },
                ),
            ),
        )
        runBlocking {
            repo.load()
            repo.saveNote(null, "Baru", "isi")
        }

        assertTrue(File(root, "store.json").isFile)
        assertFalse(File(root, "store.json.bak").exists())
        val reopened = repo(root)
        runBlocking { reopened.load() }
        assertEquals(setOf("Legacy", "Baru"), reopened.store.value.notes.map { it.title }.toSet())
    }

    @Test
    fun failedImportRemovesTheNewTextFile() {
        val root = newRoot()
        val ops = FailingKnowledgeFileOps()
        val repo = repo(root, ops)
        runBlocking { repo.load() }
        ops.failReplace = true

        val result = runBlocking {
            repo.import("nota.txt", "text/plain", null) { "hello".byteInputStream() }
        }

        assertEquals(
            KnowledgeImportFailure.STORAGE,
            (result as KnowledgeImportResult.Failure).reason,
        )
        assertTrue(File(root, "text").listFiles().isNullOrEmpty())
        val reopened = repo(root)
        runBlocking { reopened.load() }
        assertTrue(reopened.store.value.documents.isEmpty())
    }

    @Test
    fun failedDeleteKeepsDocumentAndText() {
        val root = newRoot()
        val repo = repo(root)
        val document = runBlocking {
            repo.load()
            (repo.import("nota.txt", "text/plain", null) { "hello".byteInputStream() }
                as KnowledgeImportResult.Success).document
        }
        val failing = repo(root, FailingKnowledgeFileOps(failReplace = true))

        assertFails { runBlocking { failing.deleteDocument(document.id) } }

        val reopened = repo(root)
        runBlocking { reopened.load() }
        assertEquals(1, reopened.store.value.documents.size)
        assertEquals("hello", runBlocking { reopened.openDocument(document.id) })
    }

    @Test
    fun separateInstancesDoNotOverwriteEachOther() {
        val root = newRoot()
        val first = repo(root)
        // Constructed before the first write and never loaded explicitly: its next mutation must
        // read the disk rather than publish a stale snapshot.
        val second = repo(root)
        runBlocking {
            first.load()
            first.saveNote(null, "Pertama", "satu")
        }

        runBlocking { second.saveNote(null, "Kedua", "dua") }
        runBlocking { first.load() }

        assertEquals(setOf("Pertama", "Kedua"), first.store.value.notes.map { it.title }.toSet())
    }

    @Test
    fun loadSweepsOrphanTextButKeepsImportedDocuments() {
        val root = newRoot()
        val repo = repo(root)
        val document = runBlocking {
            repo.load()
            (repo.import("nota.txt", "text/plain", null) { "hello".byteInputStream() }
                as KnowledgeImportResult.Success).document
        }
        val stray = File(root, "text/stray.txt").apply { writeText("x") }

        runBlocking { repo.load() }

        assertFalse(stray.exists())
        assertTrue(File(File(root, "text"), document.fileName).exists())
        assertEquals(1, repo.store.value.documents.size)
    }

    private fun legacyJson(): String =
        """{"version":1,"notes":[{"id":"legacy","title":"Legacy","body":"Kekal","updatedAt":1}]}"""

    private fun failingFallbackReplacer(): KnowledgeStoreReplacer = KnowledgeStoreReplacer(
        atomicMove = { source, target ->
            throw AtomicMoveNotSupportedException(source.path, target.path, "forced fallback")
        },
        rename = { source, target ->
            if (source.name == "store.json.tmp") false else source.renameTo(target)
        },
    )

    private fun newRoot(): File = folder.newFolder("knowledge")

    private fun repo(
        root: File,
        ops: KnowledgeFileOps = DefaultKnowledgeFileOps,
    ): KnowledgeRepository = KnowledgeRepository(root, clock, ops)

    private fun assertFails(block: () -> Unit): Throwable {
        val failure = runCatching(block).exceptionOrNull()
        assertNotNull("Expected a storage failure", failure)
        return failure!!
    }
}

/** Delegating file seam with switches for the failure paths under test. */
private class FailingKnowledgeFileOps(
    var failReplace: Boolean = false,
    var failWrite: Boolean = false,
) : KnowledgeFileOps {
    private val delegate = DefaultKnowledgeFileOps

    override fun read(file: File): String = delegate.read(file)

    override fun write(file: File, text: String) {
        if (failWrite) throw IOException("simulated write failure")
        delegate.write(file, text)
    }

    override fun replace(source: File, target: File) {
        if (failReplace) throw IOException("simulated replace failure")
        delegate.replace(source, target)
    }

    override fun delete(file: File) = delegate.delete(file)

    override fun list(dir: File): List<File> = delegate.list(dir)
}

/** Uses the production backup fallback while letting a test force its failure points. */
private class ReplacingKnowledgeFileOps(
    private val replacer: KnowledgeStoreReplacer,
) : KnowledgeFileOps {
    private val delegate = DefaultKnowledgeFileOps

    override fun read(file: File): String = delegate.read(file)

    override fun write(file: File, text: String) = delegate.write(file, text)

    override fun replace(source: File, target: File) = replacer.replace(source, target)

    override fun delete(file: File) = delegate.delete(file)

    override fun list(dir: File): List<File> = delegate.list(dir)
}
