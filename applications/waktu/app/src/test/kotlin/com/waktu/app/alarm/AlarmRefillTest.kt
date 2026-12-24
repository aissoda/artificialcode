package com.waktu.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class AlarmRefillTest {
    @Test
    fun `refill is scheduled for the next local 00 05`() {
        // 23:59 MYT on 1 June.
        val now = Instant.parse("2026-06-01T15:59:00Z")

        assertEquals(
            Instant.parse("2026-06-01T16:05:00Z").toEpochMilli(),
            AlarmRefill.next(now),
        )
    }

    @Test
    fun `refill after 00 05 waits until the following local midnight`() {
        // 00:06 MYT on 2 June.
        val now = Instant.parse("2026-06-01T16:06:00Z")

        assertEquals(
            Instant.parse("2026-06-02T16:05:00Z").toEpochMilli(),
            AlarmRefill.next(now),
        )
    }

    @Test
    fun `exactly 00 05 is already due so the next refill is the next day`() {
        val now = Instant.parse("2026-06-01T16:05:00Z")

        assertEquals(
            Instant.parse("2026-06-02T16:05:00Z").toEpochMilli(),
            AlarmRefill.next(now),
        )
    }
}
