package com.waktu.app.data.timetable

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RefreshWindowTest {
    @Test
    fun `uses one year outside the rollover window`() {
        assertEquals(listOf(2026), RefreshWindow.yearsFor(LocalDate.of(2026, 11, 30)))
        assertEquals(listOf(2026), RefreshWindow.yearsFor(LocalDate.of(2026, 1, 1)))
    }

    @Test
    fun `adds the next year inside the rollover window`() {
        assertEquals(listOf(2026, 2027), RefreshWindow.yearsFor(LocalDate.of(2026, 12, 20)))
        assertEquals(listOf(2028, 2029), RefreshWindow.yearsFor(LocalDate.of(2028, 12, 31)))
    }
}
