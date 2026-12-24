package com.waktu.app.data.directory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerZonesTest {
    @Test
    fun directoryContainsAllSixtyOfficialZonesWithUniqueCodes() {
        assertEquals(60, PrayerZones.all.size)
        assertEquals(60, PrayerZones.all.map { it.code }.toSet().size)
        assertEquals(14, PrayerZones.groupedByState.size)
        assertEquals(60, PrayerZones.groupedByState.sumOf { it.second.size })
    }

    @Test
    fun defaultZoneIsKualaLumpurPutrajaya() {
        assertEquals("WLY01", PrayerZones.default.code)
        assertEquals("Kuala Lumpur, Putrajaya", PrayerZones.default.locality)
        assertNotNull(PrayerZones.byCode("PRK02"))
        assertNull(PrayerZones.byCode("XXX99"))
    }

    @Test
    fun everyZoneHasResolvableCodeStateAndLocality() {
        PrayerZones.all.forEach { zone ->
            assertEquals(zone, PrayerZones.byCode(zone.code))
            assertTrue(zone.code.matches(Regex("[A-Z]{3}\\d{2}")))
            assertTrue(zone.state.isNotBlank())
            assertTrue(zone.locality.isNotBlank())
        }
    }
}
