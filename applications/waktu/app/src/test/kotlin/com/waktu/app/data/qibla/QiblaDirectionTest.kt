package com.waktu.app.data.qibla

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaDirectionTest {
    @Test
    fun computesBearingFromMalaysiaAndOtherLocations() {
        assertEquals(292.54, QiblaDirection.bearingFrom(3.1390, 101.6869), 0.05) // Kuala Lumpur
        assertEquals(292.12, QiblaDirection.bearingFrom(1.5533, 110.3592), 0.05) // Kuching
        assertEquals(118.99, QiblaDirection.bearingFrom(51.5074, -0.1278), 0.05) // London
        assertEquals(58.48, QiblaDirection.bearingFrom(40.7128, -74.0060), 0.05) // New York
    }

    @Test
    fun bearingAlwaysStaysInZeroTo360Range() {
        val samples = listOf(
            3.1390 to 101.6869,
            -6.2088 to 106.8456,
            -33.8688 to 151.2093,
            64.1466 to -21.9426,
            0.0 to 0.0,
            0.0 to 180.0,
            -89.0 to -179.0,
        )
        samples.forEach { (lat, lon) ->
            val bearing = QiblaDirection.bearingFrom(lat, lon)
            assertTrue("Bearing $bearing", bearing >= 0.0 && bearing < 360.0)
        }
    }

    @Test
    fun normalisesAndCorrectsHeadingToTrueNorth() {
        assertEquals(350.0, QiblaDirection.normalize(-10.0), 0.0001)
        assertEquals(10.0, QiblaDirection.normalize(370.0), 0.0001)
        assertEquals(0.0, QiblaDirection.normalize(720.0), 0.0001)
        assertEquals(102.5, QiblaDirection.trueHeadingFromMagnetic(100.0, 2.5), 0.0001)
        assertEquals(357.0, QiblaDirection.trueHeadingFromMagnetic(359.0, -2.0), 0.0001)
        assertEquals(2.0, QiblaDirection.trueHeadingFromMagnetic(359.0, 3.0), 0.0001)
    }

    @Test
    fun relativeAngleWrapsAroundNorth() {
        assertEquals(352.5, QiblaDirection.relativeToHeading(292.5, 300.0), 0.0001)
        assertEquals(0.0, QiblaDirection.relativeToHeading(292.5, 292.5), 0.0001)
        assertEquals(192.5, QiblaDirection.relativeToHeading(292.5, 100.0), 0.0001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidLatitude() {
        QiblaDirection.bearingFrom(91.0, 101.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidLongitude() {
        QiblaDirection.bearingFrom(3.0, -181.0)
    }

    @Test
    fun mapsSensorAccuracyStatusesIncludingUnknown() {
        assertEquals(CompassAccuracy.HIGH, CompassAccuracy.fromSensorStatus(3))
        assertEquals(CompassAccuracy.MEDIUM, CompassAccuracy.fromSensorStatus(2))
        assertEquals(CompassAccuracy.LOW, CompassAccuracy.fromSensorStatus(1))
        assertEquals(CompassAccuracy.UNRELIABLE, CompassAccuracy.fromSensorStatus(0))
        assertEquals(CompassAccuracy.UNKNOWN, CompassAccuracy.fromSensorStatus(-1))
        assertEquals(CompassAccuracy.UNKNOWN, CompassAccuracy.fromSensorStatus(99))
    }
}
