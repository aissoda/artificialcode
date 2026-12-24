package com.waktu.app.data.timetable

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Duration
import java.time.LocalDate

/** Emits the current Malaysia date and wakes at each Malaysia midnight. */
class TodayTicker(
    private val clock: Clock,
) {
    fun dates(): Flow<LocalDate> = flow {
        while (true) {
            val today = MalaysiaTime.today(clock)
            emit(today)
            val nextMidnight = today.plusDays(1).atStartOfDay(MalaysiaTime.zone).toInstant()
            val waitMillis = Duration.between(clock.instant(), nextMidnight)
                .toMillis()
                .coerceAtLeast(1L)
            delay(waitMillis)
        }
    }.distinctUntilChanged()
}
