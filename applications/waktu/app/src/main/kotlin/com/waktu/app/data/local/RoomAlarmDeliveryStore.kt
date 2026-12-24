package com.waktu.app.data.local

import com.waktu.app.alarm.AlarmDeliveryStore
import com.waktu.app.alarm.ScheduledAlarm

class RoomAlarmDeliveryStore(
    private val dao: AlarmDeliveryDao,
) : AlarmDeliveryStore {
    override suspend fun claim(alarm: ScheduledAlarm, nowMillis: Long): Boolean {
        val entity = AlarmDeliveryEntity(
            alarmKey = alarm.deliveryKey,
            zoneCode = alarm.zoneCode,
            prayerDate = alarm.date.toString(),
            prayer = alarm.prayer.code,
            triggerAtMillis = alarm.triggerAtMillis,
            claimedAtMillis = nowMillis,
        )
        return dao.insert(entity) != -1L
    }
}
