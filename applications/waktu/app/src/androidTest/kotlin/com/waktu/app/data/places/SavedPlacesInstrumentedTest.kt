package com.waktu.app.data.places

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class SavedPlacesInstrumentedTest {
    private lateinit var database: com.waktu.app.data.local.WaktuDatabase
    private lateinit var repository: PlacesRepository
    private lateinit var zoneStore: PlacesZoneSelectionStore

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            com.waktu.app.data.local.WaktuDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = PlacesRepository(
            database,
            clock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneOffset.UTC),
        )
        zoneStore = PlacesZoneSelectionStore(repository)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun multipleLabelsCanShareOneZoneAndKeepIndependentFlags() = runBlocking {
        val home = repository.add("Rumah", "PRK02", makeActive = true)
        val office = repository.add("Pejabat", "PRK02")

        assertEquals(2, repository.all().size)
        assertTrue(home.isActive)
        assertTrue(home.isDefault)
        assertFalse(office.isActive)
        assertFalse(office.isDefault)

        repository.activate(office.id)
        repository.setDefault(office.id)
        repository.toggleFavourite(office.id)

        val active = repository.current()
        assertEquals(office.id, active?.id)
        assertTrue(active?.isActive == true)
        assertTrue(active?.isDefault == true)
        assertTrue(active?.isFavourite == true)
        assertFalse(repository.all().first { it.id == home.id }.isActive)
    }

    @Test
    fun deletingTheActivePlaceFallsBackToTheDefault() = runBlocking {
        val home = repository.add("Rumah", "PRK02", makeActive = true)
        val office = repository.add("Pejabat", "PRK02")
        repository.setDefault(office.id)
        repository.activate(office.id)

        repository.remove(office.id)

        val remaining = repository.all().single()
        assertEquals(home.id, remaining.id)
        assertTrue(remaining.isActive)
        assertTrue(remaining.isDefault)
        assertEquals(home.id, repository.current()?.id)
    }

    @Test
    fun deletingTheDefaultKeepsAnotherPlaceDefaultWithoutChangingActive() = runBlocking {
        val home = repository.add("Rumah", "PRK02", makeActive = true)
        val office = repository.add("Pejabat", "PRK02")
        repository.setDefault(office.id)

        repository.remove(office.id)

        val remaining = repository.all().single()
        assertEquals(home.id, remaining.id)
        assertTrue(remaining.isActive)
        assertTrue(remaining.isDefault)
    }

    @Test
    fun deletingTheLastPlaceLeavesNoActiveOrExplicitZone() = runBlocking {
        val home = repository.add("Rumah", "PRK02", makeActive = true)

        repository.remove(home.id)

        assertTrue(repository.all().isEmpty())
        assertNull(repository.current())
        assertEquals("WLY01", zoneStore.current().code)
        assertFalse(zoneStore.isExplicitlySelected())
    }

    @Test
    fun legacyExplicitZoneAndFavouritesArePreservedOnce() = runBlocking {
        repository.importLegacy(
            selectedZoneCode = "PRK02",
            explicitSelection = true,
            favouriteCodes = setOf("PRK02", "SGR01"),
        )
        repository.importLegacy(
            selectedZoneCode = "PRK02",
            explicitSelection = true,
            favouriteCodes = setOf("PRK02", "SGR01"),
        )

        val places = repository.all()
        assertEquals(2, places.size)
        val active = places.first { it.isActive }
        assertEquals("PRK02", active.zoneCode)
        assertTrue(active.isDefault)
        assertTrue(active.isConfirmed)
        assertTrue(active.isFavourite)
        val favourite = places.first { it.zoneCode == "SGR01" }
        assertTrue(favourite.isFavourite)
        assertFalse(favourite.isActive)
        assertTrue(zoneStore.isExplicitlySelected())
    }

    @Test
    fun unconfirmedDefaultIsVisibleButCannotEnableAlarms() = runBlocking {
        repository.importLegacy(
            selectedZoneCode = null,
            explicitSelection = false,
            favouriteCodes = emptySet(),
        )

        val active = repository.current()
        assertEquals("WLY01", active?.zoneCode)
        assertTrue(active?.isActive == true)
        assertTrue(active?.isDefault == true)
        assertFalse(active?.isConfirmed == true)
        assertFalse(zoneStore.isExplicitlySelected())

        repository.activate(active!!.id)

        assertTrue(zoneStore.isExplicitlySelected())
    }

    @Test
    fun selectZoneReusesAnExistingPlaceOrCreatesAConfirmedPlace() = runBlocking {
        val home = repository.add("Rumah", "PRK02", makeActive = true)
        val selected = repository.selectZone("PRK02")

        assertEquals(home.id, selected.id)
        assertEquals(1, repository.all().size)
        assertTrue(repository.current()?.isConfirmed == true)

        val other = repository.selectZone("SGR01")
        assertEquals("SGR01", other.zoneCode)
        assertEquals(2, repository.all().size)
        assertTrue(repository.current()?.isActive == true)
    }

    @Test
    fun selectZoneCreatingAPlacePreservesTheExistingDefault() = runBlocking {
        val home = repository.add("Rumah", "PRK02", makeActive = true)
        assertTrue(home.isDefault)

        val office = repository.selectZone("SGR01")

        assertFalse(office.isDefault)
        assertTrue(repository.current()?.isActive == true)
        val keptDefault = repository.all().single { it.isDefault }
        assertEquals(home.id, keptDefault.id)
    }

    @Test
    fun concurrentSelectZoneCallsCreateOnlyOnePlaceForAZone() = runBlocking {
        coroutineScope {
            val results = (1..2).map {
                async { repository.selectZone("SGR01") }
            }.awaitAll()

            assertEquals(1, results.map { it.id }.distinct().size)
        }
        assertEquals(1, repository.all().count { it.zoneCode == "SGR01" })
    }

    @Test
    fun unknownLegacyZoneWithExplicitMarkerStaysUnconfirmed() = runBlocking {
        repository.importLegacy(
            selectedZoneCode = "NOPE99",
            explicitSelection = true,
            favouriteCodes = emptySet(),
        )

        val active = repository.current()
        assertEquals("WLY01", active?.zoneCode)
        assertFalse(active?.isConfirmed == true)
        assertFalse(zoneStore.isExplicitlySelected())
    }

    @Test
    fun deletingEveryPlaceThenRestartingLeavesNoActiveZone() = runBlocking {
        val home = repository.add("Rumah", "PRK02", makeActive = true)
        repository.remove(home.id)

        val restartedRepository = PlacesRepository(database)
        val restartedStore = PlacesZoneSelectionStore(restartedRepository)

        assertTrue(restartedRepository.all().isEmpty())
        assertNull(restartedRepository.current())
        assertEquals("WLY01", restartedStore.current().code)
        assertFalse(restartedStore.isExplicitlySelected())
    }

    @Test
    fun readsWaitForTheMigrationGate() = runBlocking {
        val readiness = PlacesReadiness()
        val gatedRepository = PlacesRepository(database, readiness = readiness)
        val gatedStore = PlacesZoneSelectionStore(gatedRepository)

        val read = async { gatedStore.current() }

        delay(100)
        assertFalse(read.isCompleted)

        readiness.markReady()

        assertEquals("WLY01", read.await().code)
    }

    @Test
    fun writesWaitForTheMigrationGate() = runBlocking {
        val readiness = PlacesReadiness()
        val gatedRepository = PlacesRepository(database, readiness = readiness)

        val write = async { gatedRepository.add("Rumah", "PRK02", makeActive = true) }

        delay(100)
        assertFalse(write.isCompleted)

        readiness.markReady()

        assertEquals("PRK02", write.await().zoneCode)
        assertEquals(1, gatedRepository.all().size)
    }
}
