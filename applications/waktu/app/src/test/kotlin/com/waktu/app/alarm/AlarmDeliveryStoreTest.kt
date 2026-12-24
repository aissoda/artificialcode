package com.waktu.app.alarm

import com.waktu.app.data.local.AlarmDeliveryDao
import com.waktu.app.data.local.AlarmDeliveryEntity
import com.waktu.app.data.local.RoomAlarmDeliveryStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class AlarmDeliveryStoreTest {
    private val alarm = ScheduledAlarm(
        zoneCode = "PRK02",
        date = LocalDate.of(2026, 6, 1),
        prayer = Prayer.DHUHR,
        time = LocalTime.of(13, 20),
        triggerAtMillis = Instant.parse("2026-06-01T05:20:00Z").toEpochMilli(),
    )

    @Test
    fun `the first claim wins and survives a process restart`() = runTest {
        val dao = FakeDao()
        val firstProcess = RoomAlarmDeliveryStore(dao)
        val secondProcess = RoomAlarmDeliveryStore(dao)

        assertTrue(firstProcess.claim(alarm, nowMillis = 1_000L))
        assertFalse(secondProcess.claim(alarm, nowMillis = 2_000L))
        assertEquals(1, dao.rows.size)
        assertEquals("PRK02|2026-06-01|dhuhr", dao.rows.single().alarmKey)
        assertEquals(1_000L, dao.rows.single().claimedAtMillis)
    }

    @Test
    fun `a legacy three part claim blocks the upgraded actual occurrence`() = runTest {
        val dao = FakeDao()
        dao.seed(
            AlarmDeliveryEntity(
                alarmKey = "PRK02|2026-06-01|dhuhr",
                zoneCode = "PRK02",
                prayerDate = alarm.date.toString(),
                prayer = "dhuhr",
                triggerAtMillis = alarm.triggerAtMillis,
                claimedAtMillis = 500L,
            ),
        )

        assertFalse(RoomAlarmDeliveryStore(dao).claim(alarm, nowMillis = 1_000L))
    }

    @Test
    fun `each distinct dated prayer occurrence has its own claim`() = runTest {
        val dao = FakeDao()
        val store = RoomAlarmDeliveryStore(dao)

        assertTrue(store.claim(alarm, nowMillis = 1_000L))
        assertTrue(store.claim(alarm.copy(prayer = Prayer.ASR, time = LocalTime.of(16, 44)), 1_001L))
        assertTrue(store.claim(alarm.copy(date = alarm.date.plusDays(1)), 1_002L))
        assertEquals(3, dao.rows.size)
    }

    private class FakeDao : AlarmDeliveryDao {
        val rows = mutableListOf<AlarmDeliveryEntity>()
        private val keys = mutableSetOf<String>()

        fun seed(entity: AlarmDeliveryEntity) {
            rows += entity
            keys += entity.alarmKey
        }

        override suspend fun insert(entity: AlarmDeliveryEntity): Long {
            if (!keys.add(entity.alarmKey)) return -1L
            rows += entity
            return rows.size.toLong()
        }
    }
}
