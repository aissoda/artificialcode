package com.waktu.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.waktu.app.WaktuApplication
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.preferences.ZoneSelectionStore
import com.waktu.app.data.places.PlacesRepository
import com.waktu.app.data.places.SavedPlace
import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.NextPrayer
import com.waktu.app.data.timetable.PrayerCountdown
import com.waktu.app.data.timetable.PrayerDay
import com.waktu.app.data.timetable.RefreshResult
import com.waktu.app.data.timetable.TimetableRepository
import com.waktu.app.data.timetable.TodayTicker
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

data class HomeUiState(
    val zone: PrayerZone = PrayerZones.default,
    val today: LocalDate = LocalDate.now(MalaysiaTime.clock()),
    val day: PrayerDay? = null,
    val tomorrowDay: PrayerDay? = null,
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val errorMessage: String? = null,
    val warningMessage: String? = null,
    val places: List<SavedPlace> = emptyList(),
    val nowMillis: Long = 0L,
    val nextPrayer: NextPrayer? = null,
) {
    val activePlace: SavedPlace?
        get() = places.firstOrNull { it.isActive }
}

class HomeViewModel(
    private val repository: TimetableRepository,
    private val zoneStore: ZoneSelectionStore,
    private val clock: Clock = MalaysiaTime.clock(),
    private val onTimetableChanged: () -> Unit = {},
    private val placesRepository: PlacesRepository? = null,
) : ViewModel() {
    private val todayTicker = TodayTicker(clock)
    private val _today = MutableStateFlow(MalaysiaTime.today(clock))

    private val _state = MutableStateFlow(HomeUiState(today = _today.value, nowMillis = clock.millis()))
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            todayTicker.dates().collect { date -> _today.value = date }
        }
        viewModelScope.launch {
            while (true) {
                val now = clock.millis()
                _state.update { current ->
                    current.copy(
                        nowMillis = now,
                        nextPrayer = countdownFor(current, now),
                    )
                }
                delay(1_000L - Math.floorMod(now, 1_000L))
            }
        }
        if (placesRepository != null) {
            viewModelScope.launch {
                placesRepository.places.collect { places ->
                    _state.update { it.copy(places = places) }
                }
            }
        }
        viewModelScope.launch {
            combine(
                zoneStore.selectedZone.distinctUntilChanged(),
                _today,
            ) { zone, date -> zone to date }
                .distinctUntilChanged()
                .collectLatest { (zone, date) ->
                    _state.update { current ->
                        current.copy(
                            zone = zone,
                            today = date,
                            day = null,
                            tomorrowDay = null,
                            isLoading = true,
                            isSyncing = false,
                            errorMessage = null,
                            warningMessage = null,
                            nextPrayer = null,
                            nowMillis = clock.millis(),
                        )
                    }
                    coroutineScope {
                        launch { refresh(zone, date, force = false) }
                        launch {
                            repository.observeDay(zone.code, date).collect { day ->
                                updateFor(zone, date) { state ->
                                    val updated = state.copy(day = day, isLoading = false)
                                    updated.copy(nextPrayer = countdownFor(updated, updated.nowMillis))
                                }
                            }
                        }
                        launch {
                            repository.observeDay(zone.code, date.plusDays(1)).collect { tomorrow ->
                                updateFor(zone, date) { state ->
                                    val updated = state.copy(tomorrowDay = tomorrow)
                                    updated.copy(nextPrayer = countdownFor(updated, updated.nowMillis))
                                }
                            }
                        }
                    }
                }
        }
    }

    /** Re-checks the Malaysia date when the screen resumes, e.g. after midnight in background. */
    fun onResume() {
        _today.value = MalaysiaTime.today(clock)
        val now = clock.millis()
        _state.update { current ->
            current.copy(nowMillis = now, nextPrayer = countdownFor(current, now))
        }
    }

    fun refresh() {
        val snapshot = _state.value
        viewModelScope.launch { refresh(snapshot.zone, snapshot.today, force = true) }
    }

    fun selectZone(zoneCode: String) {
        viewModelScope.launch {
            try {
                zoneStore.set(zoneCode)
            } catch (_: IllegalArgumentException) {
                // The picker only offers codes from the official directory.
            }
        }
    }

    fun addPlace(label: String, zoneCode: String, makeActive: Boolean = true) {
        val repository = placesRepository ?: return
        viewModelScope.launch {
            try {
                repository.add(label, zoneCode, makeActive = makeActive)
                notifyAlarmSync()
            } catch (_: IllegalArgumentException) {
                // Labels and zone codes are validated by the repository and dialog.
            }
        }
    }

    fun updatePlaceLabel(id: Long, label: String) {
        val repository = placesRepository ?: return
        viewModelScope.launch {
            try {
                repository.updateLabel(id, label)
            } catch (_: IllegalArgumentException) {
                // Empty labels are rejected; the dialog keeps its text.
            }
        }
    }

    fun activatePlace(id: Long) {
        val repository = placesRepository ?: return
        viewModelScope.launch {
            repository.activate(id)
            notifyAlarmSync()
        }
    }

    fun setDefaultPlace(id: Long) {
        val repository = placesRepository ?: return
        viewModelScope.launch {
            repository.setDefault(id)
            notifyAlarmSync()
        }
    }

    fun togglePlaceFavourite(id: Long) {
        val repository = placesRepository ?: return
        viewModelScope.launch {
            repository.toggleFavourite(id)
        }
    }

    fun removePlace(id: Long) {
        val repository = placesRepository ?: return
        viewModelScope.launch {
            repository.remove(id)
            notifyAlarmSync()
        }
    }

    private fun notifyAlarmSync() {
        try {
            onTimetableChanged()
        } catch (_: RuntimeException) {
            // Alarm reconciliation failure is visible in Tetapan.
        }
    }

    private fun countdownFor(state: HomeUiState, nowMillis: Long): NextPrayer? =
        PrayerCountdown.next(
            zoneCode = state.zone.code,
            today = state.today,
            todayDay = state.day,
            tomorrowDay = state.tomorrowDay,
            nowMillis = nowMillis,
        )

    private suspend fun refresh(zone: PrayerZone, date: LocalDate, force: Boolean) {
        updateFor(zone, date) {
            it.copy(isSyncing = true, errorMessage = null, warningMessage = null)
        }
        when (val result = repository.refresh(zone.code, force = force)) {
            is RefreshResult.Success, is RefreshResult.Skipped ->
                updateFor(zone, date) {
                    it.copy(isSyncing = false, errorMessage = null, warningMessage = null)
                }

            is RefreshResult.Partial ->
                updateFor(zone, date) {
                    it.copy(
                        isSyncing = false,
                        errorMessage = null,
                        warningMessage = "Liputan jadual belum lengkap. " +
                            "Tahun ${result.missingYears.joinToString(", ")} tidak dapat dimuatkan; " +
                            "tahun ${result.storedYears.joinToString(", ")} yang sah telah disimpan.",
                    )
                }

            is RefreshResult.Failure ->
                updateFor(zone, date) {
                    it.copy(
                        isSyncing = false,
                        errorMessage = result.reason,
                        warningMessage = null,
                    )
                }
        }
        try {
            onTimetableChanged()
        } catch (_: RuntimeException) {
            // Alarm reconciliation failures surface in Tetapan without hiding timetable state.
        }
    }

    private fun updateFor(
        zone: PrayerZone,
        date: LocalDate,
        transform: (HomeUiState) -> HomeUiState,
    ) {
        _state.update { current ->
            if (current.zone.code == zone.code && current.today == date) transform(current) else current
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as WaktuApplication
                val container = application.container
                HomeViewModel(
                    repository = container.timetableRepository,
                    zoneStore = container.selectedZoneStore,
                    clock = container.clock,
                    onTimetableChanged = container.alarmCoordinator::requestSync,
                    placesRepository = container.placesRepository,
                )
            }
        }
    }
}
