package com.waktu.app.data.location

import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones

data class ZoneSuggestions(
    val state: String,
    val localityQuery: String?,
    val zones: List<PrayerZone>,
)

/**
 * Suggests zones from a coarse reverse-geocoded address. This never chooses a zone by itself:
 * the UI must show the result and require explicit user confirmation.
 */
object ZoneSuggestion {
    private val stateAliases = mapOf(
        "kuala lumpur" to "Wilayah Persekutuan",
        "putrajaya" to "Wilayah Persekutuan",
        "labuan" to "Wilayah Persekutuan",
        "penang" to "Pulau Pinang",
        "malacca" to "Melaka",
        "negeri sembilan" to "Negeri Sembilan",
    )

    fun suggest(addressParts: List<String>): ZoneSuggestions? {
        val cleaned = addressParts
            .map { it.trim() }
            .filter { it.length >= 3 }
            .distinctBy { it.lowercase() }
        if (cleaned.isEmpty()) return null

        val states = PrayerZones.all.map { it.state }.distinct()
        val state = states.firstOrNull { state ->
            cleaned.any { part -> normalized(part) == normalized(state) }
        } ?: stateAliases.entries.firstOrNull { (alias, _) ->
            cleaned.any { part -> normalized(part) == normalized(alias) }
        }?.value ?: return null

        val inState = PrayerZones.all.filter { it.state == state }
        val localityParts = cleaned.filterNot { part ->
            normalized(part) == normalized(state)
        }
        val matched = inState.filter { zone ->
            localityParts.any { part -> zone.locality.contains(part, ignoreCase = true) }
        }
        return if (matched.isNotEmpty()) {
            ZoneSuggestions(
                state = state,
                localityQuery = localityParts.firstOrNull { part ->
                    matched.any { zone -> zone.locality.contains(part, ignoreCase = true) }
                },
                zones = matched,
            )
        } else {
            ZoneSuggestions(state = state, localityQuery = null, zones = inState)
        }
    }

    private fun normalized(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")
}
