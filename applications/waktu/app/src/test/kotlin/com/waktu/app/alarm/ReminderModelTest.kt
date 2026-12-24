package com.waktu.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReminderModelTest {
    @Test
    fun `legacy three-part keys parse as lead zero and stay cancellable`() {
        val key = ScheduledAlarm.parseLedgerKey("PRK02|2026-06-01|dhuhr")

        assertEquals("PRK02", key?.zoneCode)
        assertEquals(LocalDate.of(2026, 6, 1), key?.date)
        assertEquals(Prayer.DHUHR, key?.prayer)
        assertEquals(0, key?.leadMinutes)
        assertTrue(key?.legacy == true)
    }

    @Test
    fun `four-part keys carry the pre-reminder lead`() {
        val key = ScheduledAlarm.parseLedgerKey("PRK02|2026-06-01|dhuhr|10")

        assertEquals(10, key?.leadMinutes)
        assertFalse(key?.legacy == true)
        assertEquals(
            "PRK02|2026-06-01|dhuhr|10",
            key?.encoded,
        )
    }

    @Test
    fun `invalid keys are rejected`() {
        assertNull(ScheduledAlarm.parseLedgerKey("PRK02|not-a-date|dhuhr|0"))
        assertNull(ScheduledAlarm.parseLedgerKey("PRK02|2026-06-01|nope|0"))
        assertNull(ScheduledAlarm.parseLedgerKey("PRK02|2026-06-01|dhuhr|99"))
    }

    @Test
    fun `only ready local audio counts as playable`() {
        assertTrue(AzanAudioState(status = AzanAudioStatus.READY).hasPlayableAudio)
        AzanAudioStatus.entries.filterNot { it == AzanAudioStatus.READY }.forEach { status ->
            assertFalse(AzanAudioState(status = status).hasPlayableAudio)
        }
    }
}
