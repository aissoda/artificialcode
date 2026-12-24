package com.waktu.app.data.qibla

/**
 * Compass reliability reported from SensorManager accuracy status.
 * Values mirror SENSOR_STATUS_* constants without requiring Android in JVM tests.
 */
enum class CompassAccuracy(val label: String) {
    UNRELIABLE("Tidak boleh dipercayai"),
    LOW("Rendah"),
    MEDIUM("Sederhana"),
    HIGH("Tinggi"),
    UNKNOWN("Belum dibaca"),
    UNAVAILABLE("Tiada sensor"),
    ;

    companion object {
        fun fromSensorStatus(status: Int): CompassAccuracy = when (status) {
            3 -> HIGH
            2 -> MEDIUM
            1 -> LOW
            0 -> UNRELIABLE
            else -> UNKNOWN
        }
    }
}
