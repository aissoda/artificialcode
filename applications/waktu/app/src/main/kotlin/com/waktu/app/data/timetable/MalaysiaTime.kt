package com.waktu.app.data.timetable

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

object MalaysiaTime {
    val zone: ZoneId = ZoneId.of("Asia/Kuala_Lumpur")

    fun clock(): Clock = Clock.system(zone)

    fun today(clock: Clock): LocalDate = clock.instant().atZone(zone).toLocalDate()
}
