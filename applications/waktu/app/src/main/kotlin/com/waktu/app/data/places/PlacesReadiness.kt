package com.waktu.app.data.places

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * One-way startup gate for registered places. Until the legacy import has either completed or
 * been confirmed unnecessary, no UI, repository or alarm reader may observe an empty place table
 * and interpret it as "the user deleted every place".
 */
class PlacesReadiness {
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    suspend fun await() {
        if (!_isReady.value) _isReady.first { it }
    }

    fun markReady() {
        _isReady.value = true
    }
}
