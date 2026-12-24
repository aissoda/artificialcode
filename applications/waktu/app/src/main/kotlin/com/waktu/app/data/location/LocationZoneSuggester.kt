package com.waktu.app.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

sealed interface ZoneSuggestionResult {
    data class Success(val suggestions: ZoneSuggestions) : ZoneSuggestionResult

    data object NoPermission : ZoneSuggestionResult

    data object NoRecentLocation : ZoneSuggestionResult

    data object GeocoderUnavailable : ZoneSuggestionResult

    data class Failed(val reason: String) : ZoneSuggestionResult
}

/**
 * Uses only a recent coarse location plus reverse geocoding. The returned zones are suggestions;
 * the caller must ask the user to confirm one before changing the selected zone.
 */
class LocationZoneSuggester(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(LocationManager::class.java)
    private val geocoder = Geocoder(appContext, Locale.forLanguageTag("ms-MY"))

    suspend fun suggest(): ZoneSuggestionResult {
        if (appContext.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return ZoneSuggestionResult.NoPermission
        }
        if (locationManager == null) return ZoneSuggestionResult.NoRecentLocation
        if (!Geocoder.isPresent()) return ZoneSuggestionResult.GeocoderUnavailable

        val location = try {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
                .asSequence()
                .filter { locationManager.isProviderEnabled(it) }
                .mapNotNull { provider -> locationManager.getLastKnownLocation(provider) }
                .maxByOrNull { it.time }
        } catch (_: SecurityException) {
            return ZoneSuggestionResult.NoPermission
        } ?: return ZoneSuggestionResult.NoRecentLocation

        return try {
            val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                awaitAddress(location.latitude, location.longitude)
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(location.latitude, location.longitude, 1)
                        ?.firstOrNull()
                }
            } ?: return ZoneSuggestionResult.NoRecentLocation

            val parts = listOfNotNull(
                address.locality,
                address.subLocality,
                address.subAdminArea,
                address.adminArea,
                address.thoroughfare,
                address.featureName,
            )
            val suggestions = ZoneSuggestion.suggest(parts)
                ?: return ZoneSuggestionResult.NoRecentLocation
            ZoneSuggestionResult.Success(suggestions)
        } catch (error: Exception) {
            ZoneSuggestionResult.Failed(error.message ?: "Pengesanan lokasi gagal.")
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun awaitAddress(
        latitude: Double,
        longitude: Double,
    ): android.location.Address? = suspendCancellableCoroutine { continuation ->
        geocoder.getFromLocation(
            latitude,
            longitude,
            1,
            object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<android.location.Address>) {
                    if (continuation.isActive) continuation.resume(addresses.firstOrNull())
                }

                override fun onError(errorMessage: String?) {
                    if (continuation.isActive) continuation.resume(null)
                }
            },
        )
    }
}
