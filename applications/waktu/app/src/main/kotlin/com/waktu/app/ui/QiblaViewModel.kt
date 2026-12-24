package com.waktu.app.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.waktu.app.data.qibla.CompassAccuracy
import com.waktu.app.data.qibla.QiblaDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class QiblaLocationStatus { NOT_REQUESTED, PERMISSION_REQUIRED, LOADING, READY, UNAVAILABLE }

data class QiblaUiState(
    val locationStatus: QiblaLocationStatus = QiblaLocationStatus.NOT_REQUESTED,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val qiblaBearing: Double? = null,
    val trueHeading: Double? = null,
    val relativeAngle: Double? = null,
    val declinationEast: Double? = null,
    val accuracy: CompassAccuracy = CompassAccuracy.UNKNOWN,
    val sensorAvailable: Boolean = true,
    val locationAgeMinutes: Long? = null,
)

/**
 * True-north Qibla compass. Bearing is calculated from the device's last-known
 * coarse/fine location; heading comes from the rotation-vector sensor or the
 * geomagnetic rotation-vector sensor and is corrected with GeomagneticField
 * declination. Sensor accuracy is surfaced in UI; low accuracy requires figure-8
 * recalibration rather than silently trusting the reading.
 */
class QiblaViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {
    private val _state = MutableStateFlow(QiblaUiState())
    val state: StateFlow<QiblaUiState> = _state.asStateFlow()

    private val sensorManager: SensorManager? = application.getSystemService(SensorManager::class.java)
    private val locationManager: LocationManager? = application.getSystemService(LocationManager::class.java)
    private var compassRegistered = false
    private var lastMagneticHeading: Double? = null
    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    fun startCompass() {
        if (compassRegistered) return
        val manager = sensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: manager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        if (manager == null || sensor == null) {
            _state.update {
                it.copy(
                    sensorAvailable = false,
                    accuracy = CompassAccuracy.UNAVAILABLE,
                    trueHeading = null,
                    relativeAngle = null,
                )
            }
            return
        }
        compassRegistered = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        if (!compassRegistered) {
            _state.update {
                it.copy(
                    sensorAvailable = false,
                    accuracy = CompassAccuracy.UNAVAILABLE,
                    trueHeading = null,
                    relativeAngle = null,
                )
            }
        } else {
            _state.update {
                it.copy(
                    sensorAvailable = true,
                    accuracy = if (it.accuracy == CompassAccuracy.UNAVAILABLE) CompassAccuracy.UNKNOWN else it.accuracy,
                )
            }
        }
    }

    fun stopCompass() {
        if (compassRegistered) {
            sensorManager?.unregisterListener(this)
            compassRegistered = false
        }
    }

    fun refreshLocation() {
        val app = getApplication<Application>()
        if (app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            _state.update {
                it.copy(
                    locationStatus = QiblaLocationStatus.PERMISSION_REQUIRED,
                    latitude = null,
                    longitude = null,
                    qiblaBearing = null,
                    declinationEast = null,
                    trueHeading = null,
                    relativeAngle = null,
                    locationAgeMinutes = null,
                )
            }
            return
        }
        _state.update { it.copy(locationStatus = QiblaLocationStatus.LOADING) }
        try {
            val manager = locationManager
            if (manager == null) {
                markLocationUnavailable()
                return
            }
            val candidates = manager.getProviders(true).mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }
            val best = candidates.maxByOrNull { it.time }
            if (best == null) {
                markLocationUnavailable()
                return
            }
            val bearing = QiblaDirection.bearingFrom(best.latitude, best.longitude)
            val now = System.currentTimeMillis()
            val declination = GeomagneticField(
                best.latitude.toFloat(),
                best.longitude.toFloat(),
                0f,
                now,
            ).declination.toDouble()
            val ageMinutes = ((now - best.time).coerceAtLeast(0L)) / 60_000L
            _state.update {
                it.copy(
                    locationStatus = QiblaLocationStatus.READY,
                    latitude = best.latitude,
                    longitude = best.longitude,
                    qiblaBearing = bearing,
                    declinationEast = declination,
                    locationAgeMinutes = ageMinutes,
                )
            }
            updateHeading()
        } catch (_: SecurityException) {
            markLocationMissing(QiblaLocationStatus.PERMISSION_REQUIRED)
        } catch (_: Exception) {
            markLocationUnavailable()
        }
    }

    private fun markLocationUnavailable() = markLocationMissing(QiblaLocationStatus.UNAVAILABLE)

    private fun markLocationMissing(status: QiblaLocationStatus) {
        _state.update {
            it.copy(
                locationStatus = status,
                latitude = null,
                longitude = null,
                qiblaBearing = null,
                declinationEast = null,
                trueHeading = null,
                relativeAngle = null,
                locationAgeMinutes = null,
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.values.size < 3) return
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientation)
        val magnetic = try {
            QiblaDirection.normalize(Math.toDegrees(orientation[0].toDouble()))
        } catch (_: IllegalArgumentException) {
            return
        }
        lastMagneticHeading = magnetic
        updateHeading()
    }

    private fun updateHeading() {
        val current = _state.value
        val magnetic = lastMagneticHeading
        val qibla = current.qiblaBearing
        val declination = current.declinationEast
        if (magnetic == null || qibla == null || declination == null) {
            _state.update { it.copy(trueHeading = null, relativeAngle = null) }
            return
        }
        val trueHeading = QiblaDirection.trueHeadingFromMagnetic(magnetic, declination)
        val relative = QiblaDirection.relativeToHeading(qibla, trueHeading)
        _state.update { it.copy(trueHeading = trueHeading, relativeAngle = relative) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        _state.update { it.copy(accuracy = CompassAccuracy.fromSensorStatus(accuracy)) }
    }

    override fun onCleared() {
        stopCompass()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as Application
                QiblaViewModel(application)
            }
        }
    }
}
