package com.waktu.app.data.places

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PlacesMigrationTest {
    private val snapshot = LegacyPlacesSnapshot(
        selectedZoneCode = "PRK02",
        explicitSelection = true,
        favouriteCodes = setOf("SGR01"),
        migrated = false,
    )

    @Test
    fun transientReadFailureRetriesAndImportsOnceReadinessIsKnown() = runBlocking {
        val source = FakeSource(
            snapshots = ArrayDeque(listOf(Result.failure(IOException("read failed")), Result.success(snapshot))),
        )
        val importer = FakeImporter()
        val readiness = PlacesReadiness()

        PlacesMigration(source, importer, readiness, retryDelayMillis = 0).migrate()

        assertEquals(1, importer.calls)
        assertEquals("PRK02", importer.zoneCode)
        assertTrue(importer.explicit)
        assertEquals(setOf("SGR01"), importer.favouriteCodes)
        assertTrue(source.marked)
        assertTrue(readiness.isReady.value)
    }

    @Test
    fun importFailureRetriesBeforeMarkingMigrated() = runBlocking {
        val source = FakeSource(snapshots = ArrayDeque(listOf(Result.success(snapshot))))
        val importer = FakeImporter(failuresRemaining = 1)
        val readiness = PlacesReadiness()

        PlacesMigration(source, importer, readiness, retryDelayMillis = 0).migrate()

        assertEquals(2, importer.calls)
        assertTrue(source.marked)
        assertTrue(readiness.isReady.value)
    }

    @Test
    fun markerWriteFailureRetriesWithoutWritingMigratedEarly() = runBlocking {
        val source = FakeSource(
            snapshots = ArrayDeque(listOf(Result.success(snapshot))),
            markFailuresRemaining = 1,
        )
        val importer = FakeImporter()
        val readiness = PlacesReadiness()

        PlacesMigration(source, importer, readiness, retryDelayMillis = 0).migrate()

        assertEquals(2, importer.calls)
        assertTrue(source.marked)
        assertTrue(readiness.isReady.value)
    }

    @Test
    fun failedReadNeverMarksMigratedOrRetriesWithAnEmptySnapshot() = runTest {
        val source = FakeSource(
            snapshots = ArrayDeque(listOf(Result.failure(IOException("read failed")))),
        )
        val importer = FakeImporter()
        val readiness = PlacesReadiness()
        val job = backgroundScope.launch {
            PlacesMigration(source, importer, readiness, retryDelayMillis = 1_000).migrate()
        }

        runCurrent()

        assertEquals(0, importer.calls)
        assertFalse(source.marked)
        assertFalse(readiness.isReady.value)
        job.cancel()
    }

    @Test
    fun alreadyMigratedStateOpensGateWithoutImport() = runBlocking {
        val source = FakeSource(
            snapshots = ArrayDeque(listOf(Result.success(snapshot.copy(migrated = true)))),
        )
        val importer = FakeImporter()
        val readiness = PlacesReadiness()

        PlacesMigration(source, importer, readiness, retryDelayMillis = 0).migrate()

        assertEquals(0, importer.calls)
        assertTrue(readiness.isReady.value)
    }

    private class FakeSource(
        private val snapshots: ArrayDeque<Result<LegacyPlacesSnapshot>>,
        private var markFailuresRemaining: Int = 0,
    ) : LegacyPlacesSource {
        var marked = false

        override suspend fun snapshot(): LegacyPlacesSnapshot {
            val result = if (snapshots.size > 1) snapshots.removeFirst() else snapshots.first()
            return result.getOrThrow()
        }

        override suspend fun markMigrated() {
            if (markFailuresRemaining > 0) {
                markFailuresRemaining--
                throw IOException("marker write failed")
            }
            marked = true
        }
    }

    private class FakeImporter(
        private var failuresRemaining: Int = 0,
    ) : PlacesImporter {
        var calls = 0
        var zoneCode: String? = null
        var explicit: Boolean = false
        var favouriteCodes: Set<String> = emptySet()

        override suspend fun importLegacy(
            selectedZoneCode: String?,
            explicitSelection: Boolean,
            favouriteCodes: Set<String>,
        ) {
            calls++
            if (failuresRemaining > 0) {
                failuresRemaining--
                throw IOException("import failed")
            }
            zoneCode = selectedZoneCode
            explicit = explicitSelection
            this.favouriteCodes = favouriteCodes
        }
    }
}
