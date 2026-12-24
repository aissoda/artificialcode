package com.waktu.app.data.qibla

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Great-circle initial bearing to Masjid al-Haram, Makkah, measured clockwise
 * from true north. Device heading is corrected from magnetic to true north with
 * GeomagneticField declination before [relativeToHeading] is applied.
 */
object QiblaDirection {
    const val KAABA_LATITUDE = 21.4225
    const val KAABA_LONGITUDE = 39.8262

    fun bearingFrom(latitude: Double, longitude: Double): Double {
        require(latitude.isFinite() && latitude in -90.0..90.0) { "Latitud tidak sah" }
        require(longitude.isFinite() && longitude in -180.0..180.0) { "Longitud tidak sah" }
        val phi1 = Math.toRadians(latitude)
        val phi2 = Math.toRadians(KAABA_LATITUDE)
        val deltaLambda = Math.toRadians(KAABA_LONGITUDE - longitude)
        val y = sin(deltaLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
        return normalize(Math.toDegrees(atan2(y, x)))
    }

    /** Normalises degrees to [0, 360). */
    fun normalize(degrees: Double): Double {
        require(degrees.isFinite()) { "Darjah tidak sah" }
        val wrapped = degrees % 360.0
        return if (wrapped < 0.0) wrapped + 360.0 else wrapped
    }

    /** Declination from GeomagneticField is positive east: true = magnetic + east declination. */
    fun trueHeadingFromMagnetic(magneticHeading: Double, declinationEast: Double): Double =
        normalize(magneticHeading + declinationEast)

    fun relativeToHeading(qiblaBearing: Double, trueHeading: Double): Double =
        normalize(qiblaBearing - trueHeading)
}
