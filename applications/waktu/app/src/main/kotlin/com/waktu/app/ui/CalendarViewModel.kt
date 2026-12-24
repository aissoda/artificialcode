package com.waktu.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.waktu.app.WaktuApplication
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.hijri.HijriCalendar
import com.waktu.app.data.hijri.HijriMonthRef
import com.waktu.app.data.hijri.HijriMonthView
import com.waktu.app.data.preferences.ZoneSelectionStore
import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.PrayerDay
import com.waktu.app.data.timetable.TimetableRepository
import com.waktu.app.data.timetable.TodayTicker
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

data class CalendarUiState(
    val zone: PrayerZone = PrayerZones.default,
    val today: LocalDate = LocalDate.now(MalaysiaTime.clock()),
    val todayDay: PrayerDay? = null,
    val selectedDate: LocalDate = LocalDate.now(MalaysiaTime.clock()),
    val day: PrayerDay? = null,
    val months: List<HijriMonthRef> = emptyList(),
    val selectedMonth: HijriMonthRef? = null,
    val monthView: HijriMonthView? = null,
    val isLoading: Boolean = true,
)

/**
 * Shows Hijri dates only from cached JAKIM prayer rows: today's verified Hijri
 * date plus a month grid built from the same rows. No Hijri arithmetic or
 * tabular fallback is used.
 */
class CalendarViewModel(
    private val repository: TimetableRepository,
    private val zoneStore: ZoneSelectionStore,
    clock: Clock = MalaysiaTime.clock(),
) : ViewModel() {
    private val todayTicker = TodayTicker(clock)
    private val _state = MutableStateFlow(CalendarUiState(today = MalaysiaTime.today(clock)))
    val state: StateFlow<CalendarUiState> = _state.asStateFlow()

    private var selectedRef: HijriMonthRef? = null
    private var latestDays: List<PrayerDay> = emptyList()
    private var latestZoneCode: String = _state.value.zone.code

    init {
        viewModelScope.launch {
            combine(
                zoneStore.selectedZone.distinctUntilChanged(),
                todayTicker.dates(),
            ) { zone, date -> zone to date }
                .distinctUntilChanged()
                .collectLatest { (zone, date) ->
                    selectedRef = null
                    latestDays = emptyList()
                    latestZoneCode = zone.code
                    _state.update {
                        it.copy(
                            zone = zone,
                            today = date,
                            todayDay = null,
                            selectedDate = date,
                            day = null,
                            months = emptyList(),
                            selectedMonth = null,
                            monthView = null,
                            isLoading = true,
                        )
                    }
                    val from = date.minusDays(60)
                    val to = date.plusDays(430)
                    repository.observeRange(zone.code, from, to).collect { days ->
                        latestDays = days
                        latestZoneCode = zone.code
                        val todayRow = days.firstOrNull { it.date == date }
                        val selectedDate = _state.value.selectedDate
                        val selectedRow = days.firstOrNull { it.date == selectedDate }
                        val months = HijriCalendar.availableMonths(days, zone.code)
                        val currentRef = todayRow?.let { HijriCalendar.parse(it.hijri) }
                            ?.let { HijriMonthRef(it.year, it.month) }
                        val chosen = selectedRef?.takeIf { it in months }
                            ?: currentRef?.takeIf { it in months }
                            ?: months.lastOrNull()
                        selectedRef = chosen
                        _state.update { current ->
                            if (current.zone.code == zone.code && current.today == date) {
                                current.copy(
                                    todayDay = todayRow,
                                    selectedDate = selectedDate,
                                    day = selectedRow,
                                    months = months,
                                    selectedMonth = chosen,
                                    monthView = chosen?.let { HijriCalendar.buildMonth(days, zone.code, it) },
                                    isLoading = false,
                                )
                            } else {
                                current
                            }
                        }
                    }
                }
        }
    }

    fun selectMonth(ref: HijriMonthRef) {
        val current = _state.value
        if (ref !in current.months || latestZoneCode != current.zone.code) return
        selectedRef = ref
        val view = HijriCalendar.buildMonth(latestDays, latestZoneCode, ref)
        _state.update { it.copy(selectedMonth = ref, monthView = view) }
    }

    /** The planner can select uncached days, but only verified rows supply Hijri data. */
    fun selectDate(date: LocalDate) {
        val current = _state.value
        if (latestZoneCode != current.zone.code) return
        val row = latestDays.firstOrNull { it.date == date }
        val ref = row?.let { HijriCalendar.parse(it.hijri) }?.let { HijriMonthRef(it.year, it.month) }
        val chosen = ref?.takeIf { it in current.months } ?: current.selectedMonth
        selectedRef = chosen
        _state.update {
            it.copy(
                selectedDate = date,
                day = row,
                selectedMonth = chosen,
                monthView = chosen?.let { month ->
                    HijriCalendar.buildMonth(latestDays, latestZoneCode, month)
                },
            )
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as WaktuApplication
                val container = application.container
                CalendarViewModel(
                    repository = container.timetableRepository,
                    zoneStore = container.selectedZoneStore,
                    clock = container.clock,
                )
            }
        }
    }
}
