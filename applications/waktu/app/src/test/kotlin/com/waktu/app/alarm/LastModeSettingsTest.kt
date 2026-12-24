package com.waktu.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Test

class LastModeSettingsTest {
    @Test
    fun `switching a prayer off remembers the last deliberate mode`() {
        val settings = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = emptySet(),
            storedModes = setOf("fajr:off"),
            storedLastModes = setOf("fajr:azan"),
        )

        assertEquals(ReminderMode.OFF, settings.modeOf(Prayer.FAJR))
        assertEquals(ReminderMode.AZAN, settings.lastModeOf(Prayer.FAJR))
    }

    @Test
    fun `last mode falls back to the current mode then the prayer default`() {
        val settings = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = emptySet(),
            storedModes = setOf("dhuhr:short"),
        )

        assertEquals(ReminderMode.SHORT, settings.lastModeOf(Prayer.DHUHR))
        assertEquals(ReminderMode.FULL, settings.lastModeOf(Prayer.ASR))
        assertEquals(ReminderMode.AZAN, settings.lastModeOf(Prayer.SYURUK))
    }

    @Test
    fun `off is never retained as a last mode`() {
        val settings = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = emptySet(),
            storedModes = setOf("isha:vibrate"),
            storedLastModes = setOf("isha:off"),
        )

        assertEquals(ReminderMode.VIBRATE, settings.lastModeOf(Prayer.ISHA))
    }
}
